package com.tianji.learning.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tianji.api.client.course.CatalogueClient;
import com.tianji.api.client.course.CourseClient;
import com.tianji.api.dto.IdAndNumDTO;
import com.tianji.api.dto.course.CataSimpleInfoDTO;
import com.tianji.api.dto.course.CourseFullInfoDTO;
import com.tianji.api.dto.course.CourseSimpleInfoDTO;
import com.tianji.common.domain.dto.PageDTO;
import com.tianji.common.domain.query.PageQuery;
import com.tianji.common.exceptions.BadRequestException;
import com.tianji.common.utils.BeanUtils;
import com.tianji.common.utils.CollUtils;
import com.tianji.common.utils.DateUtils;
import com.tianji.common.utils.UserContext;
import com.tianji.learning.domain.po.LearningLesson;
import com.tianji.learning.domain.po.LearningRecord;
import com.tianji.learning.domain.vo.LearningLessonVO;
import com.tianji.learning.domain.vo.LearningPlanPageVO;
import com.tianji.learning.domain.vo.LearningPlanVO;
import com.tianji.learning.enums.LessonStatus;
import com.tianji.learning.enums.PlanStatus;
import com.tianji.learning.mapper.LearningLessonMapper;
import com.tianji.learning.mapper.LearningRecordMapper;
import com.tianji.learning.service.ILearningLessonService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * <p>
 * 学生课程表 服务实现类
 * </p>
 *
 * @author lesama
 * @since 2026-12-01
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class LearningLessonServiceImpl extends ServiceImpl<LearningLessonMapper, LearningLesson>
        implements ILearningLessonService {

    private final CourseClient courseClient;
    private final CatalogueClient catalogueClient;

    private final LearningRecordMapper learningRecordMapper;

    @Override
    @Transactional
    public void addUserLessons(Long userId, List<Long> courseIds) {
        if (CollUtils.isEmpty(courseIds)) {
            log.warn("课程id列表为空，无需添加");
            return;
        }

        // 1. 查询用户已拥有的课程ID，过滤出真正需要新增的
        List<Long> needAddCourseIds = courseIds.stream()
                .filter(cid -> !exists(userId, cid))
                .collect(Collectors.toList());

        if (CollUtils.isEmpty(needAddCourseIds)) {
            log.info("用户{}的课程已全部存在，无需重复添加", userId);
            return;
        }

        // 2. 基于courseClient获取课程有效期等信息
        List<CourseSimpleInfoDTO> courseInfoList = courseClient.getSimpleInfoList(needAddCourseIds);
        if (CollUtils.isEmpty(courseInfoList)) {
            log.error("课程信息为空，无法添加");
            return;
        }

        // 3. 循环处理课程数据，构建实体
        List<LearningLesson> list = new ArrayList<>(courseInfoList.size());
        LocalDateTime now = LocalDateTime.now();
        for (CourseSimpleInfoDTO cInfo : courseInfoList) {
            LearningLesson lesson = new LearningLesson();
            lesson.setUserId(userId);
            lesson.setCourseId(cInfo.getId());
            lesson.setCreateTime(now);

            // 计算过期时间
            Integer validDuration = cInfo.getValidDuration();
            if (validDuration != null && validDuration > 0) {
                lesson.setExpireTime(now.plusMonths(validDuration));
            } else {
                // 如果没有有效期限制，可以设置为一个很久的默认时间，或者保持null
                lesson.setExpireTime(now.plusYears(100));
            }
            list.add(lesson);
        }

        // 4. 批量新增
        saveBatch(list);
    }

    @Override
    public PageDTO<LearningLessonVO> queryMyLessons(PageQuery query) {
        // 1. 获取当前登录用户
        Long userId = UserContext.getUser();

        // 2. 查询用户课程
        Page<LearningLesson> page = lambdaQuery()
                .eq(LearningLesson::getUserId, userId)
                .page(query.toMpPage("latest_learn_time", false));
        List<LearningLesson> records = page.getRecords();

        // 3. 查询课程详情
        // 构建map，key为courseId， value为course本身
        Map<Long, CourseSimpleInfoDTO> cMap = getCourseSimpleInfoMap(records);

        // 4. 构建VO
        List<LearningLessonVO> vos = new ArrayList<>(records.size());
        for (LearningLesson record : records) {
            CourseSimpleInfoDTO cInfo = cMap.get(record.getCourseId());
            LearningLessonVO vo = BeanUtils.copyBean(record, LearningLessonVO.class);
            vo.setCourseName(cInfo.getName());
            vo.setCourseCoverUrl(cInfo.getCoverUrl());
            vo.setSections(cInfo.getSectionNum());
            vos.add(vo);
        }
        return PageDTO.of(page, vos);
    }

    @Override
    public LearningLessonVO queryMyCurrentLesson() {
        // 1. 获取当前登录用户
        Long userId = UserContext.getUser();
        // 2. 查询用户当前课程
        LearningLesson currentLesson = lambdaQuery()
                .eq(LearningLesson::getUserId, userId)
                .eq(LearningLesson::getStatus, LessonStatus.LEARNING.getValue())
                .orderByDesc(LearningLesson::getLatestLearnTime)
                .last("limit 1")
                .one();
        if (currentLesson == null) {
            return null;
        }

        // 3. 查询课程详情
        CourseFullInfoDTO currentCourse = courseClient.getCourseInfoById(currentLesson.getCourseId(), false, false);
        if (currentCourse == null) {
            throw new BadRequestException("当前课程不存在");
        }
        LearningLessonVO vo = BeanUtils.copyBean(currentLesson, LearningLessonVO.class);
        vo.setCourseName(currentCourse.getName());
        vo.setCourseCoverUrl(currentCourse.getCoverUrl());
        vo.setSections(currentCourse.getSectionNum());

        // 4. 查询当前学习的总课程数
        Integer courseAmount = lambdaQuery()
                .eq(LearningLesson::getUserId, userId)
                .count();
        vo.setCourseAmount(courseAmount);

        // 5. 查询最近学习的小节
        List<CataSimpleInfoDTO> cataInfos = catalogueClient.batchQueryCatalogue(CollUtils.singletonList(currentLesson.getLatestSectionId()));
        CataSimpleInfoDTO latestSection = cataInfos.get(0);
        vo.setLatestSectionName(latestSection.getName());
        vo.setLatestSectionIndex(latestSection.getCIndex());
        return vo;
    }

    @Override
    public void removeUserLessons(Long userId, List<Long> courseIds) {
        remove(Wrappers.lambdaQuery(LearningLesson.class)
                .eq(LearningLesson::getUserId, userId)
                .in(LearningLesson::getCourseId, courseIds));
    }

    @Override
    public void removeUserLesson(Long courseId) {
        remove(Wrappers.lambdaQuery(LearningLesson.class)
                .eq(LearningLesson::getCourseId, courseId)
                .eq(LearningLesson::getUserId, UserContext.getUser()));
    }

    @Override
    public boolean validateLesson(Long courseId) {
        // 1. 获取当前登录用户
        Long userId = UserContext.getUser();
        // 2. 判断用户课程是否存在
        LearningLesson lesson = lambdaQuery()
                .eq(LearningLesson::getUserId, userId)
                .eq(LearningLesson::getCourseId, courseId)
                .one();
        return lesson != null && lesson.getStatus() != LessonStatus.EXPIRED;
    }

    @Override
    public LearningLessonVO queryLessonDetail(Long courseId) {
        // 1. 获取当前登录用户
        Long userId = UserContext.getUser();
        // 2. 查询用户课程
        LearningLesson lesson = lambdaQuery()
                .eq(LearningLesson::getUserId, userId)
                .eq(LearningLesson::getCourseId, courseId)
                .one();
        return BeanUtils.copyBean(lesson, LearningLessonVO.class);
    }

    @Override
    public Integer countLessonUsers(Long courseId) {
        return lambdaQuery()
                .eq(LearningLesson::getCourseId, courseId)
                .count();
    }

    @Override
    public void addLessonPlan(Long courseId, Integer weekFreq) {
        // update learning_lesson set week_freq = weekFreq where course_id = courseId and user_id = userId
        Long userId = UserContext.getUser();
        LearningLesson learningLesson = queryUserLesson(userId, courseId);
        if (learningLesson == null) {
            throw new BadRequestException("课程不存在");
        }
        LearningLesson l = new LearningLesson();
        l.setId(learningLesson.getId());
        l.setWeekFreq(weekFreq);
        if(learningLesson.getPlanStatus() == PlanStatus.NO_PLAN) {
            l.setPlanStatus(PlanStatus.PLAN_RUNNING);
        }
        updateById(l);

    }

    @Override
    public LearningLesson queryUserLesson(Long userId, Long courseId) {
        return lambdaQuery().eq(LearningLesson::getUserId, userId).eq(LearningLesson::getCourseId, courseId).one();
    }

    @Override
    public LearningPlanPageVO queryMyPlans(PageQuery query) {
        LearningPlanPageVO result = new LearningPlanPageVO();
        // 1. 获取当前登录用户
        Long userId = UserContext.getUser();

        // 2. 获取本周的起始时间
        LocalDate now = LocalDate.now();
        LocalDateTime begin = DateUtils.getWeekBeginTime(now);
        LocalDateTime end = DateUtils.getWeekEndTime(now);

        // 3. 查询总的统计数据
        // 3.1 本周总的已学习小节数量 SELECT * FROM `learning_record` WHERE user_id = 2 AND finished = 1 AND finish_time > '2022-10-15' AND finish_time < '2027-01-01';
        Integer weekFinished = learningRecordMapper.selectCount(Wrappers.lambdaQuery(LearningRecord.class)
                .eq(LearningRecord::getUserId, userId)
                .eq(LearningRecord::getFinished, 1)
                .gt(LearningRecord::getFinishTime, begin)
                .lt(LearningRecord::getFinishTime, end));
        result.setWeekFinished(weekFinished);

        // 3.2 本周总的计划学习小节数量 SELECT SUM(week_freq) FROM `learning_lesson` WHERE user_id = 2 AND `status` IN (0, 1);
        Integer weekTotalPlan = getBaseMapper().queryTotalPlan(userId);
        result.setWeekTotalPlan(weekTotalPlan);

        // TODO 3.3 本周学习积分

        // 4. 查询分页数据
        // 4.1 分页查询课表信息以及学习计划信息
        Page<LearningLesson> page = lambdaQuery()
                .eq(LearningLesson::getUserId, userId)
                .eq(LearningLesson::getPlanStatus, PlanStatus.PLAN_RUNNING)
                .in(LearningLesson::getStatus, LessonStatus.NOT_BEGIN, LessonStatus.LEARNING)
                .page(query.toMpPage("latest_learn_time", false));
        List<LearningLesson> records = page.getRecords();
        if(CollUtils.isEmpty(records)) {
            return result.pageInfo(PageDTO.empty(page));
        }

        // 4.2 查询课表对应课程信息
        Map<Long, CourseSimpleInfoDTO> cMap = getCourseSimpleInfoMap(records);

        // 4.3 统计每一个课程本周已学习小节数量
        List<IdAndNumDTO> learnedSections = learningRecordMapper.countLearnedSections(userId, begin, end);
        Map<Long, Integer> countMap = IdAndNumDTO.toMap(learnedSections);

        // 4.4 封装为vo返回
        List<LearningPlanVO> vos = new ArrayList<>(records.size());
        for (LearningLesson record : records) {
            CourseSimpleInfoDTO cInfo = cMap.get(record.getCourseId());
            LearningPlanVO vo = BeanUtils.copyBean(record, LearningPlanVO.class);
            if (cInfo != null) {
                vo.setCourseName(cInfo.getName());
                vo.setSections(cInfo.getSectionNum());
            }
            vo.setWeekLearnedSections(countMap.getOrDefault(record.getCourseId(), 0));
            vos.add(vo);
        }
        return result.pageInfo(PageDTO.of(page, vos));
    }

    @Override
    public int expireLesson() {
        // 1.获取当前时间
        LocalDateTime now = LocalDateTime.now();
        // 2.将已到期的未学习、学习中的课程状态改为已过期
        // update learning_lesson set status = 3, update_time = now where status in (0, 1) and expire_time <= now
        return baseMapper.update(null, Wrappers.lambdaUpdate(LearningLesson.class)
                .set(LearningLesson::getStatus, LessonStatus.EXPIRED)
                .set(LearningLesson::getUpdateTime, now)
                .in(LearningLesson::getStatus, LessonStatus.NOT_BEGIN, LessonStatus.LEARNING)
                .le(LearningLesson::getExpireTime, now));
    }

    /**
     * 判断某个用户的某门课程是否已经存在
     */
    private boolean exists(Long userId, Long courseId) {
        return lambdaQuery()
                .eq(LearningLesson::getUserId, userId)
                .eq(LearningLesson::getCourseId, courseId)
                .count() > 0;
    }

    private Map<Long, CourseSimpleInfoDTO> getCourseSimpleInfoMap(List<LearningLesson> records) {
        Set<Long> cIds = records.stream().map(LearningLesson::getCourseId).collect(Collectors.toSet());

        // 3. 查询课程详情
        List<CourseSimpleInfoDTO> cInfolist = courseClient.getSimpleInfoList(cIds);
        if (CollUtils.isEmpty(cInfolist)) {
            throw new BadRequestException("课程不存在");
        }
        // 构建map，key为courseId， value为course本身
        return cInfolist.stream().collect(Collectors.toMap(CourseSimpleInfoDTO::getId, c -> c));

    }
}