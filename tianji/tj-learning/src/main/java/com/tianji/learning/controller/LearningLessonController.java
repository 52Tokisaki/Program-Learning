package com.tianji.learning.controller;


import com.tianji.common.domain.dto.PageDTO;
import com.tianji.common.domain.query.PageQuery;
import com.tianji.learning.domain.dto.LearningPlanDTO;
import com.tianji.learning.domain.vo.LearningLessonVO;
import com.tianji.learning.domain.vo.LearningPlanPageVO;
import com.tianji.learning.service.ILearningLessonService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * <p>
 * 学生课程表 前端控制器
 * </p>
 *
 * @author lesama
 * @since 2026-12-01
 */
@RestController
@RequestMapping("/lessons")
@Api(tags = "学习课程接口")
@RequiredArgsConstructor
public class LearningLessonController {
    private final ILearningLessonService lessonService;

    @GetMapping("/page")
    @ApiOperation("分页查询我的课程")
    public PageDTO<LearningLessonVO> queryMyLessons(PageQuery query) {
        return lessonService.queryMyLessons(query);
    }

    @GetMapping("/now")
    @ApiOperation("查询正在学习的课程")
    public LearningLessonVO queryMyCurrentLesson() {
        return lessonService.queryMyCurrentLesson();
    }

    @DeleteMapping("/{courseId}")
    @ApiOperation("用户删除课程")
    public void removeUserLesson(@PathVariable("courseId") Long courseId) {
        lessonService.removeUserLesson(courseId);
    }

    @GetMapping("/{courseId}/valid")
    @ApiOperation("校验当前用户是否可以学习当前课程")
    public boolean validateLesson(@PathVariable("courseId") Long courseId) {
        return lessonService.validateLesson(courseId);
    }

    @GetMapping("/{courseId}")
    @ApiOperation("查询课程详情")
    public LearningLessonVO queryLessonDetail(@PathVariable("courseId") Long courseId) {
        return lessonService.queryLessonDetail(courseId);
    }

    @GetMapping("/{courseId}/count")
    @ApiOperation("统计课程的学习人数")
    public Integer countLessonUsers(@PathVariable("courseId") Long courseId) {
        return lessonService.countLessonUsers(courseId);
    }

    @PostMapping("/plans")
    @ApiOperation("添加课程计划")
    public void addLessonPlan(@RequestBody LearningPlanDTO learningPlanDTO) {
        lessonService.addLessonPlan(learningPlanDTO.getCourseId(), learningPlanDTO.getFreq());
    }

    @ApiOperation("查询我的学习计划")
    @GetMapping("/plans")
    public LearningPlanPageVO queryMyPlans(PageQuery query){
        return lessonService.queryMyPlans(query);
    }
}
