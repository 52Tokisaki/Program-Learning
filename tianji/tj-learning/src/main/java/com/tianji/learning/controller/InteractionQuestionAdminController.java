package com.tianji.learning.controller;


import com.tianji.common.domain.dto.PageDTO;
import com.tianji.learning.domain.dto.QuestionFormDTO;
import com.tianji.learning.domain.query.QuestionAdminPageQuery;
import com.tianji.learning.domain.query.QuestionPageQuery;
import com.tianji.learning.domain.vo.QuestionAdminVO;
import com.tianji.learning.domain.vo.QuestionVO;
import com.tianji.learning.service.IInteractionQuestionService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;

/**
 * <p>
 * 互动提问的问题表 前端控制器
 * </p>
 *
 * @author lesama
 * @since 2026-12-10
 */
@RestController
@RequestMapping("/admin/questions")
@Api(tags = "互动问题的回答或评论")
@RequiredArgsConstructor
public class InteractionQuestionAdminController {

    private final IInteractionQuestionService questionService;

    @GetMapping("/page")
    @ApiOperation("管理端分页查询互动问题")
    public PageDTO<QuestionAdminVO> queryAdminQuestionPage(QuestionAdminPageQuery query) {
        return questionService.queryAdminQuestionPage(query);
    }

    @PutMapping("/{id}/hidden/{hidden}")
    @ApiOperation("管理端隐藏或显示互动问题")
    public void updateQuestionHidden(@PathVariable Long id, @PathVariable Boolean hidden) {
        questionService.updateQuestionHidden(id, hidden);
    }

    @GetMapping("/{id}")
    @ApiOperation("管理端根据id获取互动问题详情")
    public QuestionAdminVO getQuestionAdminVO(@PathVariable Long id) {
        return questionService.getQuestionAdminVO(id);
    }
}
