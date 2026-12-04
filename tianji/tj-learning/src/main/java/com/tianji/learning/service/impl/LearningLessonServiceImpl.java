package com.tianji.learning.service.impl;

import com.tianji.api.client.course.CourseClient;
import com.tianji.api.dto.course.CourseSimpleInfoDTO;
import com.tianji.common.domain.dto.PageDTO;
import com.tianji.common.domain.query.PageQuery;
import com.tianji.common.utils.CollUtils;
import com.tianji.learning.domain.po.LearningLesson;
import com.tianji.learning.domain.vo.LearningLessonVO;
import com.tianji.learning.mapper.LearningLessonMapper;
import com.tianji.learning.service.ILearningLessonService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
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
        return null;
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
}