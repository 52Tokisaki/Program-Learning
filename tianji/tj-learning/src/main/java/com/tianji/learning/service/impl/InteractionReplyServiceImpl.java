package com.tianji.learning.service.impl;

import com.tianji.common.utils.UserContext;
import com.tianji.learning.domain.dto.ReplyDTO;
import com.tianji.learning.domain.po.InteractionQuestion;
import com.tianji.learning.domain.po.InteractionReply;
import com.tianji.learning.enums.QuestionStatus;
import com.tianji.learning.mapper.InteractionQuestionMapper;
import com.tianji.learning.mapper.InteractionReplyMapper;
import com.tianji.learning.service.IInteractionReplyService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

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
        } else {
            // 上级回答id不为空，说明当前为评论，则需要累加回答下的评论次数
            InteractionReply parentReply = getById(answerId);
            parentReply.setReplyTimes(parentReply.getReplyTimes() + 1);
            updateById(parentReply);
        }
    }
}
