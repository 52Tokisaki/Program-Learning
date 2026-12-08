package com.tianji.learning.handler;

import com.tianji.learning.service.ILearningLessonService;
import com.xxl.job.core.handler.annotation.XxlJob;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * <p>
 * 学习中心定时任务
 * </p>
 *
 * @author lesama
 * @since 2026-12-08
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class LearningJobHandler {

    private final ILearningLessonService lessonService;

    /**
     * 检查课程是否过期，过期则将课程状态修改为已过期
     */
    @XxlJob("expireLesson")
    public void expireLesson() {
        int count = lessonService.expireLesson();
        log.info("课程过期检查完成，本次更新{}条", count);
    }
}
