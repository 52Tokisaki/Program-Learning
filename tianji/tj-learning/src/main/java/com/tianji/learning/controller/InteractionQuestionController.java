package com.tianji.learning.controller;


import com.tianji.learning.domain.dto.QuestionFormDTO;
import com.tianji.learning.service.IInteractionQuestionService;
import io.swagger.annotations.Api;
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
@RequestMapping("/questions")
@Api(tags = "互动问题的回答或评论")
@RequiredArgsConstructor
public class InteractionQuestionController {

    private final IInteractionQuestionService questionService;

    @PostMapping
    public void saveQuestion(@Valid @RequestBody QuestionFormDTO questionDTO) {
        questionService.saveQuestion(questionDTO);
    }

    @PutMapping("/{id}")
    public void updateQuestion(@RequestBody QuestionFormDTO questionDTO, @PathVariable Long id) {
        questionService.updateQuestion(questionDTO, id);
    }
}
