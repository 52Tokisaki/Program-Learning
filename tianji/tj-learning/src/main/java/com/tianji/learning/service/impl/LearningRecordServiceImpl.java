package com.tianji.learning.service.impl;

import com.tianji.api.client.course.CourseClient;
import com.tianji.api.dto.course.CourseFullInfoDTO;
import com.tianji.api.dto.leanring.LearningLessonDTO;
import com.tianji.api.dto.leanring.LearningRecordDTO;
import com.tianji.common.exceptions.BizIllegalException;
import com.tianji.common.exceptions.DbException;
import com.tianji.common.utils.BeanUtils;
import com.tianji.common.utils.UserContext;
import com.tianji.learning.domain.dto.LearningRecordFormDTO;
import com.tianji.learning.domain.po.LearningLesson;
import com.tianji.learning.domain.po.LearningRecord;
import com.tianji.learning.enums.LessonStatus;
import com.tianji.learning.enums.SectionType;
import com.tianji.learning.mapper.LearningRecordMapper;
import com.tianji.learning.service.ILearningLessonService;
import com.tianji.learning.service.ILearningRecordService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * <p>
 * 学习记录表 服务实现类
 * </p>
 *
 * @author lesama
 * @since 2026-12-08
 */
@Service
@RequiredArgsConstructor
public class LearningRecordServiceImpl extends ServiceImpl<LearningRecordMapper, LearningRecord> implements ILearningRecordService {

    private final ILearningLessonService lessonService;
    private final CourseClient courseClient;

    @Override
    public LearningLessonDTO queryLearningRecordByCourse(Long courseId) {
        // 1. 获取当前登录用户
        Long userId = UserContext.getUser();
        // 2. 查询课程学习信息
        LearningLesson lesson = lessonService.queryUserLesson(userId, courseId);
        if (lesson == null) {
            return null;
        }
        // 3. 查询课程学习记录 select * from learning_record where user_id = ? and lesson_id = ?
        List<LearningRecord> records = lambdaQuery()
                .eq(LearningRecord::getUserId, userId)
                .eq(LearningRecord::getLessonId, lesson.getId())
                .list();

        LearningLessonDTO dto = new LearningLessonDTO();
        dto.setId(lesson.getId());
        dto.setLatestSectionId(lesson.getLatestSectionId());
        dto.setRecords(BeanUtils.copyList(records, LearningRecordDTO.class));
        return dto;
    }

    @Override
    public void addLearningRecord(LearningRecordFormDTO recordDTO) {
        // 1. 获取当前登录用户
        Long userId = UserContext.getUser();

        // 2. 判断学习类型
        boolean finished = false;
        if (recordDTO.getSectionType().equalsValue(SectionType.EXAM.getValue())) {
            // 考试类型
            finished = handleExamRecord(userId, recordDTO);
        } else {
            // 视频类型
            finished = handleVideoRecord(userId, recordDTO);
        }

        // 3. 处理课表
        handleLearningLessonsChanges(recordDTO, finished);
    }

    private void handleLearningLessonsChanges(LearningRecordFormDTO recordDTO, boolean finished) {
        // 根据课表id查询课表
        LearningLesson lesson = lessonService.getById(recordDTO.getLessonId());
        if (lesson == null) {
            throw new BizIllegalException("课表不存在");
        }

        // 判断当前课程小节是否全部学习完
        boolean allLearned = false;
        if (finished) {
            // 获取课程信息
            CourseFullInfoDTO course = courseClient.getCourseInfoById(lesson.getCourseId(), false, false);
            if (course == null) {
                throw new BizIllegalException("课程不存在");
            }
            allLearned = lesson.getLearnedSections() + 1 >= course.getSectionNum();
        }

        boolean success = lessonService.lambdaUpdate()
                .set(lesson.getLearnedSections() == 0, LearningLesson::getStatus, LessonStatus.LEARNING.getValue())
                .set(allLearned, LearningLesson::getStatus, LessonStatus.FINISHED.getValue())
                .set(!finished, LearningLesson::getLatestSectionId, recordDTO.getSectionId())
                .set(!finished, LearningLesson::getLatestLearnTime, recordDTO.getCommitTime())
                .setSql("learned_sections = learned_sections + 1")
                .eq(LearningLesson::getId, lesson.getId())
                .update();
        if(!success) {
            throw new DbException("更新课表失败");
        }
    }

    private boolean handleVideoRecord(Long userId, LearningRecordFormDTO recordDTO) {
        // 判断视频学习记录是否已存在
        LearningRecord oldRecord = lambdaQuery()
                .eq(LearningRecord::getUserId, userId)
                .eq(LearningRecord::getSectionId, recordDTO.getSectionId())
                .one();

        if (oldRecord == null) {
            // 不存在，新增
            LearningRecord record = BeanUtils.copyBean(recordDTO, LearningRecord.class);
            record.setUserId(userId);
            boolean success = save(record);
            if(!success) {
                throw new DbException("新增视频记录失败");
            }
            return false;
        }

        // 存在，更新 ，判断完成，播放进度超过50%
        // 判断是否为第一次完成
        boolean finished = !oldRecord.getFinished() && recordDTO.getMoment() * 2 >= recordDTO.getDuration();
        boolean success = lambdaUpdate()
                .set(LearningRecord::getMoment, recordDTO.getMoment())
                .set(finished, LearningRecord::getFinished, finished) // 第一次完成才更新
                .set(finished, LearningRecord::getFinishTime, recordDTO.getCommitTime()) // 第一次完成才更新
                .eq(LearningRecord::getId, oldRecord.getId())
                .update();
        if(!success) {
            throw new DbException("更新视频记录失败");
        }
        return finished;
    }

    private boolean handleExamRecord(Long userId, LearningRecordFormDTO recordDTO) {
        // 考试记录直接 新增
        // 将dto转换为po
        LearningRecord po = BeanUtils.copyBean(recordDTO, LearningRecord.class);
        po.setUserId(userId);
        po.setFinished(true); // 考试类型直接设置为完成
        po.setFinishTime(recordDTO.getCommitTime());

        boolean success = save(po);
        if(!success) {
            throw new DbException("新增考试记录失败");
        }
        return true;
    }
}
