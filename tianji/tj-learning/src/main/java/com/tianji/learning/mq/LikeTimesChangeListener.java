package com.tianji.learning.mq;

import com.tianji.api.dto.remark.LikedTimesDTO;
import com.tianji.common.constants.MqConstants;
import com.tianji.common.utils.CollUtils;
import com.tianji.learning.domain.po.InteractionReply;
import com.tianji.learning.service.IInteractionReplyService;
import com.tianji.learning.service.ILearningLessonService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.amqp.core.ExchangeTypes;
import org.springframework.amqp.rabbit.annotation.Exchange;
import org.springframework.amqp.rabbit.annotation.Queue;
import org.springframework.amqp.rabbit.annotation.QueueBinding;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class LikeTimesChangeListener {
    private final IInteractionReplyService interactionReplyService;

    @RabbitListener(
            bindings = @QueueBinding(
                    value = @Queue(name = "qa.liked.times.queue", durable = "true"),
                    exchange = @Exchange(value = MqConstants.Exchange.LIKE_RECORD_EXCHANGE, type = ExchangeTypes.TOPIC),
                    key = MqConstants.Key.QA_LIKED_TIMES_KEY
            )
    )
    public void listenLikeTimesChange(List<LikedTimesDTO> dtos) {
        List<InteractionReply> interactionReplies = CollUtils.newArrayList();
        for (LikedTimesDTO dto : dtos) {
            log.info("接收到点赞数量变化消息，bizId：{}，likedTimes：{}", dto.getBizId(), dto.getLikedTimes());
            InteractionReply interactionReply = new InteractionReply();
            interactionReply.setId(dto.getBizId());
            interactionReply.setLikedTimes(dto.getLikedTimes());
            interactionReplies.add(interactionReply);
        }
        interactionReplyService.updateBatchById(interactionReplies);
    }

}