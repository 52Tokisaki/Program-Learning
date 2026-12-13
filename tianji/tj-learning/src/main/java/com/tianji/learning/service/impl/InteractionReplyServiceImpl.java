package com.tianji.learning.service.impl;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tianji.api.client.remark.RemarkClient;
import com.tianji.api.client.user.UserClient;
import com.tianji.api.dto.user.UserDTO;
import com.tianji.common.autoconfigure.mq.RabbitMqHelper;
import com.tianji.common.constants.MqConstants;
import com.tianji.common.domain.dto.PageDTO;
import com.tianji.common.exceptions.BadRequestException;
import com.tianji.common.utils.BeanUtils;
import com.tianji.common.utils.CollUtils;
import com.tianji.common.utils.UserContext;
import com.tianji.learning.domain.dto.ReplyDTO;
import com.tianji.learning.domain.po.InteractionQuestion;
import com.tianji.learning.domain.po.InteractionReply;
import com.tianji.learning.domain.query.ReplyPageQuery;
import com.tianji.learning.domain.vo.ReplyVO;
import com.tianji.learning.enums.QuestionStatus;
import com.tianji.learning.mapper.InteractionQuestionMapper;
import com.tianji.learning.mapper.InteractionReplyMapper;
import com.tianji.learning.service.IInteractionReplyService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * <p>
 * 互动问题的回答或评论 服务实现类
 * </p>
 *
 * @author lesama
 * @since 2026-12-10
 */
@Service
@RequiredArgsConstructor
public class InteractionReplyServiceImpl extends ServiceImpl<InteractionReplyMapper, InteractionReply> implements IInteractionReplyService {

    private final InteractionQuestionMapper questionMapper;
    private final UserClient userClient;
    private final RemarkClient remarkClient;
    private final RabbitMqHelper mqHelper;

    @Override
    public void saveReply(ReplyDTO reply) {
        Long userId = UserContext.getUser();
        Long answerId = reply.getAnswerId();
        Long questionId = reply.getQuestionId();

        InteractionReply interactionReply = new InteractionReply();
        interactionReply.setContent(reply.getContent());
        interactionReply.setQuestionId(questionId);
        interactionReply.setAnswerId(answerId);
        interactionReply.setTargetReplyId(reply.getTargetReplyId());
        interactionReply.setTargetUserId(reply.getTargetUserId());
        interactionReply.setAnonymity(reply.getAnonymity());
        interactionReply.setUserId(userId);
        save(interactionReply);
        if (answerId == null) {
            // 上级回答id为空， 说明当前为回答，则需要修改问题最近一次回答id并累加回答次数
            InteractionQuestion question = questionMapper.selectById(questionId);
            question.setLatestAnswerId(interactionReply.getId());
            // 判断是否为学生提交
            if (reply.getIsStudent()) {
                // 是学生提交，则要累加问题的回答次数
                question.setAnswerTimes(question.getAnswerTimes() + 1);
                // 并设置问题为未查看状态
                question.setStatus(QuestionStatus.UN_CHECK);
            }
            questionMapper.updateById(question);
            // 完成回答，积分+5
            mqHelper.send(
                    MqConstants.Exchange.LEARNING_EXCHANGE,
                    MqConstants.Key.WRITE_REPLY,
                    userId
            );
        } else {
            // 上级回答id不为空，说明当前为评论，则需要累加回答下的评论次数
            InteractionReply parentReply = getById(answerId);
            parentReply.setReplyTimes(parentReply.getReplyTimes() + 1);
            updateById(parentReply);
        }
    }

    @Override
    public PageDTO<ReplyVO> queryReplyPage(ReplyPageQuery query, boolean isAdmin) {
        Long answerId = query.getAnswerId();
        Long questionId = query.getQuestionId();
        if (answerId == null && questionId == null) {
            throw new BadRequestException("回答id和问题id不能同时为空");
        }
        Page<InteractionReply> page = lambdaQuery()
                .select(InteractionReply.class, info -> isAdmin || !info.getProperty().equals("hidden"))
                .eq(answerId != null, InteractionReply::getAnswerId, answerId)
                .eq(questionId != null, InteractionReply::getQuestionId, questionId)
                .eq(!isAdmin, InteractionReply::getHidden, false)
                .page(query.toMpPageDefaultSortByCreateTimeDesc());
        List<InteractionReply> records = page.getRecords();
        if (CollUtils.isEmpty(records)) {
            return PageDTO.empty(page);
        }
        Set<Long> userIds = new HashSet<>();
        for (InteractionReply record : records) {
            userIds.add(record.getUserId());
            userIds.add(record.getTargetUserId());
        }
        List<UserDTO> userDTOS = userClient.queryUserByIds(userIds);
        Map<Long, String> userMap = userDTOS.stream().collect(Collectors.toMap(UserDTO::getId, UserDTO::getName));
        // 查询当前分页的点赞信息
        Set<Long> bizLiked = remarkClient.isBizLiked(records.stream().map(InteractionReply::getId).collect(Collectors.toList()));
        return PageDTO.of(page, records.stream().map(record -> {
            ReplyVO vo = BeanUtils.copyBean(record, ReplyVO.class);
            vo.setUserName(userMap.get(record.getUserId()));
            vo.setTargetUserName(userMap.get(record.getTargetUserId()));
            vo.setLiked(bizLiked.contains(record.getId()));
            return vo;
        }).collect(Collectors.toList()));
    }

    @Override
    public void updateReplyHidden(Long id, boolean hidden) {
        InteractionReply reply = lambdaQuery()
                .eq(InteractionReply::getId, id)
                .one();
        reply.setHidden(hidden);
        updateById(reply);
        // 如果隐藏的是回答，则该回答下的所有评论也要隐藏
        if (reply.getAnswerId() == null || reply.getAnswerId() == 0) {
            lambdaUpdate()
                    .eq(InteractionReply::getAnswerId, reply.getId())
                    .set(InteractionReply::getHidden, hidden)
                    .update();
        }
    }
}
