package com.tianji.learning.service.impl;

import com.tianji.common.utils.BeanUtils;
import com.tianji.common.utils.UserContext;
import com.tianji.learning.domain.dto.QuestionFormDTO;
import com.tianji.learning.domain.po.InteractionQuestion;
import com.tianji.learning.mapper.InteractionQuestionMapper;
import com.tianji.learning.service.IInteractionQuestionService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/**
 * <p>
 * 互动提问的问题表 服务实现类
 * </p>
 *
 * @author lesama
 * @since 2026-12-10
 */
@Service
public class InteractionQuestionServiceImpl extends ServiceImpl<InteractionQuestionMapper, InteractionQuestion> implements IInteractionQuestionService {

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
}
