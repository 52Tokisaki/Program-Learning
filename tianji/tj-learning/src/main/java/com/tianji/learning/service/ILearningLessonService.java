package com.tianji.learning.service;

import com.tianji.common.domain.dto.PageDTO;
import com.tianji.common.domain.query.PageQuery;
import com.tianji.learning.domain.po.LearningLesson;
import com.baomidou.mybatisplus.extension.service.IService;
import com.tianji.learning.domain.vo.LearningLessonVO;
import com.tianji.learning.domain.vo.LearningPlanPageVO;

import java.util.List;

/**
 * <p>
 * 学生课程表 服务类
 * </p>
 *
 * @author lesama
 * @since 2026-12-01
 */
public interface ILearningLessonService extends IService<LearningLesson> {

    void addUserLessons(Long userId, List<Long> courseIds);

    PageDTO<LearningLessonVO> queryMyLessons(PageQuery query);

    LearningLessonVO queryMyCurrentLesson();

    void removeUserLessons(Long userId, List<Long> courseIds);

    void removeUserLesson(Long courseId);

    boolean validateLesson(Long courseId);

    LearningLessonVO queryLessonDetail(Long courseId);

    Integer countLessonUsers(Long courseId);

    void addLessonPlan(Long courseId, Integer weekFreq);

    LearningLesson queryUserLesson(Long userId, Long courseId);

    LearningPlanPageVO queryMyPlans(PageQuery query);

    /**
     * 将已到期的课程状态修改为已过期
     *
     * @return 本次更新的数据条数
     */
    int expireLesson();
}
