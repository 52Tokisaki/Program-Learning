package com.tianji.learning.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tianji.api.cache.CategoryCache;
import com.tianji.api.client.course.CatalogueClient;
import com.tianji.api.client.course.CourseClient;
import com.tianji.api.client.search.SearchClient;
import com.tianji.api.client.user.UserClient;
import com.tianji.api.dto.course.CataSimpleInfoDTO;
import com.tianji.api.dto.course.CourseFullInfoDTO;
import com.tianji.api.dto.course.CourseSimpleInfoDTO;
import com.tianji.api.dto.user.UserDTO;
import com.tianji.common.domain.dto.PageDTO;
import com.tianji.common.exceptions.BadRequestException;
import com.tianji.common.utils.BeanUtils;
import com.tianji.common.utils.CollUtils;
import com.tianji.common.utils.StringUtils;
import com.tianji.common.utils.UserContext;
import com.tianji.learning.domain.dto.QuestionFormDTO;
import com.tianji.learning.domain.po.InteractionQuestion;
import com.tianji.learning.domain.po.InteractionReply;
import com.tianji.learning.domain.query.QuestionAdminPageQuery;
import com.tianji.learning.domain.query.QuestionPageQuery;
import com.tianji.learning.domain.vo.QuestionAdminVO;
import com.tianji.learning.domain.vo.QuestionVO;
import com.tianji.learning.enums.QuestionStatus;
import com.tianji.learning.mapper.InteractionQuestionMapper;
import com.tianji.learning.service.IInteractionQuestionService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.tianji.learning.service.IInteractionReplyService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * <p>
 * 互动提问的问题表 服务实现类
 * </p>
 *
 * @author lesama
 * @since 2026-12-10
 */
@Service
@RequiredArgsConstructor
public class InteractionQuestionServiceImpl extends ServiceImpl<InteractionQuestionMapper, InteractionQuestion> implements IInteractionQuestionService {

    private final IInteractionReplyService replyService;
    private final UserClient userClient;
    private final CourseClient courseClient;
    private final CatalogueClient catalogueClient;
    private  final SearchClient searchClient;
    private final CategoryCache categoryCache;

    @Override
    public void saveQuestion(QuestionFormDTO questionDTO) {
        // 1. 将DTO转换为PO
        InteractionQuestion question = BeanUtils.copyBean(questionDTO, InteractionQuestion.class);

        // 2. 获取当前用户ID
        Long userId = UserContext.getUser();
        question.setUserId(userId);

        // 3. 保存问题
        save(question);
    }

    @Override
    public void updateQuestion(QuestionFormDTO questionDTO, Long id) {
        InteractionQuestion question = BeanUtils.copyBean(questionDTO, InteractionQuestion.class);
        question.setId(id);
        updateById(question);
    }

    @Override
    public PageDTO<QuestionVO> queryQuestionPage(QuestionPageQuery query) {
        // 1. 检验请求参数
        Long sectionId = query.getSectionId();
        Long courseId = query.getCourseId();
        Boolean onlyMine = query.getOnlyMine();
        if (sectionId == null && courseId == null) {
            throw new BadRequestException("课程id 和 小节id 不能同时为空");
        }
        // 2. 查询问题分页列表
        Long userId = UserContext.getUser();
        Page<InteractionQuestion> page = lambdaQuery()
                .select(InteractionQuestion.class, info -> !info.getProperty().equals("description"))
                .eq(sectionId != null, InteractionQuestion::getSectionId, sectionId)
                .eq(courseId != null, InteractionQuestion::getCourseId, courseId)
                .eq(onlyMine != null && onlyMine, InteractionQuestion::getUserId, userId)
                .eq(InteractionQuestion::getHidden, false)
                .page(query.toMpPageDefaultSortByCreateTimeDesc());
        List<InteractionQuestion> records = page.getRecords();
        if (CollUtils.isEmpty(records)) {
            return PageDTO.empty(page);
        }

        // 3. 获取所需用户信息和最新回答信息
        Set<Long> userIds = new HashSet<>();
        Set<Long> answerIds = new HashSet<>();
        // 3.1 遍历问题列表获取提问人集合和最新回答集合
        for (InteractionQuestion record : records) {
            if (!record.getAnonymity()) {
                userIds.add(record.getUserId());
            }
            answerIds.add(record.getLatestAnswerId());
        }
        // 3.2 获取最新回答列表得到最新回答的内容和回答人集合
        Map<Long, InteractionReply> replyMap = new HashMap<>();
        answerIds.remove(null);
        List<InteractionReply> replyList = replyService.listByIds(answerIds);
        for (InteractionReply reply : replyList) {
            if (!reply.getAnonymity()) {
                userIds.add(reply.getUserId());
            }
            replyMap.put(reply.getId(), reply);
        }

        // 3.3 获取用户信息
        userIds.remove(null);
        List<UserDTO> users = userClient.queryUserByIds(userIds);
        Map<Long, UserDTO> userMap = users.stream().collect(Collectors.toMap(UserDTO::getId, u -> u));

        // 4. 转换VO
        List<QuestionVO> vos = new ArrayList<>(records.size());
        for (InteractionQuestion record : records) {
            QuestionVO vo = BeanUtils.copyBean(record, QuestionVO.class);
            UserDTO user = userMap.get(record.getUserId());
            if (user != null) {
                vo.setUserName(user.getName());
                vo.setUserIcon(user.getIcon());
            }
            InteractionReply latestReply = replyMap.get(record.getLatestAnswerId());
            if (latestReply != null) {
                vo.setLatestReplyContent(latestReply.getContent());
                UserDTO replyUser = userMap.get(latestReply.getUserId());
                if (replyUser != null) {
                    vo.setLatestReplyUser(replyUser.getName());
                }
            }
            vos.add(vo);
        }
        return PageDTO.of(page, vos);
    }

    @Override
    public QuestionVO getQuestionById(Long id) {
        // 1. 根据id查询问题
        InteractionQuestion question = getById(id);
        // 2. 校验数据
        if (question == null || question.getHidden()) {
            return null;
        }
        // 3. 查询用户信息
        UserDTO user = new UserDTO();
        if (!question.getAnonymity()) {
            user = userClient.queryUserById(question.getUserId());
        }
        // 4. 转换VO
        QuestionVO vo = BeanUtils.copyBean(question, QuestionVO.class);
        if (user != null) {
            vo.setUserName(user.getName());
            vo.setUserIcon(user.getIcon());
        }
        return vo;
    }

    @Override
    public void deleteQuestion(Long id) {
        // 1. 查询问题是否存在
        InteractionQuestion question = getById(id);
        if (question == null) {
            return;
        }
        // 2. 判断是否是当前用户提问的
        Long userId = UserContext.getUser();
        // 3. 如果不是则报错
        if (!userId.equals(question.getUserId())) {
            throw new BadRequestException("无权限删除");
        }
        // 4. 如果是则删除问题
        removeById(id);
        // 5. 然后删除问题下的回答及评论
        replyService.remove(Wrappers.lambdaQuery(InteractionReply.class).eq(InteractionReply::getQuestionId, id));
    }

    @Override
    public PageDTO<QuestionAdminVO> queryAdminQuestionPage(QuestionAdminPageQuery query) {
        // 1. 根据课程名称搜索课程id
        String courseName = query.getCourseName();
        List<Long> courseIds = null;
        if (StringUtils.isNotBlank(courseName)) {
            courseIds = searchClient.queryCoursesIdByName(courseName);
            if (CollUtils.isEmpty(courseIds)) {
                return PageDTO.empty(0L, 0L);
            }
        }

        // 2. 分页查询问题列表
        LocalDateTime beginTime = query.getBeginTime();
        LocalDateTime endTime = query.getEndTime();
        Integer status = query.getStatus();
        Page<InteractionQuestion> page = lambdaQuery()
                .in(courseIds != null, InteractionQuestion::getCourseId, courseIds)
                .ge(beginTime != null, InteractionQuestion::getCreateTime, beginTime)
                .le(endTime != null, InteractionQuestion::getCreateTime, endTime)
                .eq(status != null, InteractionQuestion::getStatus, status)
                .page(query.toMpPageDefaultSortByCreateTimeDesc());
        List<InteractionQuestion> records = page.getRecords();
        if (CollUtils.isEmpty(records)) {
            return PageDTO.empty(page);
        }

        // 3. 查询用户信息、课程信息、章节信息
        Set<Long> userIds = new HashSet<>();
        Set<Long> courseIdsSet = new HashSet<>();
        Set<Long> cataIds = new HashSet<>();
        for (InteractionQuestion record : records) {
            userIds.add(record.getUserId());
            courseIdsSet.add(record.getCourseId());
            cataIds.add(record.getSectionId());
        }
        List<UserDTO> users = userClient.queryUserByIds(userIds);
        Map<Long, UserDTO> userMap = new HashMap<>();
        if (CollUtils.isNotEmpty(users)) {
            userMap = users.stream().collect(Collectors.toMap(UserDTO::getId, u -> u));
        }
        List<CourseSimpleInfoDTO> courseList = courseClient.getSimpleInfoList(courseIdsSet);
        Map<Long, CourseSimpleInfoDTO> courseMap = new HashMap<>();
        if (CollUtils.isNotEmpty(courseList)) {
            courseMap = courseList.stream().collect(Collectors.toMap(CourseSimpleInfoDTO::getId, c -> c));
        }
        List<CataSimpleInfoDTO> cataList = catalogueClient.batchQueryCatalogue(cataIds);
        Map<Long, String> cataMap = new HashMap<>();
        if (CollUtils.isNotEmpty(cataList)) {
            cataMap = cataList.stream().collect(Collectors.toMap(CataSimpleInfoDTO::getId, CataSimpleInfoDTO::getName));
        }

        // 4. 转换为VO
        List<QuestionAdminVO> vos = new ArrayList<>(records.size());
        for (InteractionQuestion record : records) {
            QuestionAdminVO vo = BeanUtils.copyBean(record, QuestionAdminVO.class);
            UserDTO user = userMap.get(record.getUserId());
            if (user != null) {
                vo.setUserName(user.getName());
                vo.setUserIcon(user.getIcon());
            }
            CourseSimpleInfoDTO course = courseMap.get(record.getCourseId());
            if (course != null) {
                vo.setCourseName(course.getName());
                vo.setCategoryName(categoryCache.getCategoryNames(course.getCategoryIds()));
            }
            vo.setChapterName(cataMap.getOrDefault(record.getChapterId(), ""));
            vo.setSectionName(cataMap.getOrDefault(record.getSectionId(), ""));

            vos.add(vo);
        }
        return PageDTO.of(page, vos);
    }

    @Override
    public void updateQuestionHidden(Long id, Boolean hidden) {
        lambdaUpdate()
                .eq(InteractionQuestion::getId, id)
                .set(InteractionQuestion::getHidden, hidden)
                .update();
    }

    @Override
    public QuestionAdminVO getQuestionAdminVO(Long id) {
        // 1. 根据id查询问题
        InteractionQuestion question = getById(id);
        // 2. 查询用户信息
        UserDTO user = userClient.queryUserById(question.getUserId());
        // 3. 查询课程、章节信息
        CourseFullInfoDTO course = courseClient.getCourseInfoById(question.getCourseId(), false, true);
        List<Long> teacherIds = course.getTeacherIds();
        List<UserDTO> teachers = null;
        if (CollUtils.isNotEmpty(teacherIds)) {
            teachers = userClient.queryUserByIds(teacherIds);
        }
        List<CataSimpleInfoDTO> catalogues = catalogueClient.batchQueryCatalogue(List.of(question.getSectionId()));
        Map<Long, String> cataMap = catalogues.stream().collect(Collectors.toMap(CataSimpleInfoDTO::getId, CataSimpleInfoDTO::getName));
        // 4. 转换VO
        QuestionAdminVO vo = BeanUtils.copyBean(question, QuestionAdminVO.class);
        if (user != null) {
            vo.setUserName(user.getName());
            vo.setUserIcon(user.getIcon());
        }
        vo.setCourseName(course.getName());
        if (CollUtils.isNotEmpty(teachers)) {
            vo.setTeacherName(teachers.stream().map(UserDTO::getName).collect(Collectors.joining(",")));
        }
        vo.setCategoryName(categoryCache.getCategoryNames(course.getCategoryIds()));
        vo.setChapterName(cataMap.getOrDefault(question.getChapterId(), ""));
        vo.setSectionName(cataMap.getOrDefault(question.getSectionId(), ""));
        // 5. 修改问题查看状态为已查看
        lambdaUpdate()
                .eq(InteractionQuestion::getId, id)
                .set(InteractionQuestion::getStatus, QuestionStatus.CHECKED)
                .update();
        return vo;
    }
}
