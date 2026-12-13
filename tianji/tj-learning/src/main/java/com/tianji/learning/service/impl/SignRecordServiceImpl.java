package com.tianji.learning.service.impl;

import com.tianji.common.autoconfigure.mq.RabbitMqHelper;
import com.tianji.common.constants.MqConstants;
import com.tianji.common.exceptions.BizIllegalException;
import com.tianji.common.utils.BooleanUtils;
import com.tianji.common.utils.CollUtils;
import com.tianji.common.utils.DateUtils;
import com.tianji.common.utils.UserContext;
import com.tianji.learning.constants.RedisConstants;
import com.tianji.learning.domain.vo.SignResultVO;
import com.tianji.learning.mq.message.SignInMessage;
import com.tianji.learning.service.ISignRecordService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.connection.BitFieldSubCommands;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class SignRecordServiceImpl implements ISignRecordService {

    private final StringRedisTemplate redisTemplate;
    private final RabbitMqHelper mqHelper;

    @Override
    public SignResultVO addSignRecord() {
        // 1. 签到
        // 1.1 获取用户ID
        Long userId = UserContext.getUser();
        // 1.2 获取当前日期
        LocalDate now = LocalDate.now();
        // 1.3 获取key
        String key = RedisConstants.SIGN_RECORD_KEY_PREFIX
                + userId + now.format(DateUtils.SIGN_DATE_SUFFIX_FORMATTER);
        // 1.4 获取偏移量
        int offset = now.getDayOfMonth() - 1;
        // 1.5 保存签到信息
        Boolean exist = redisTemplate.opsForValue().setBit(key, offset, true);
        if (BooleanUtils.isTrue(exist)) {
            throw new BizIllegalException("不允许重复签到");
        }

        // 2. 计算连续签到天数
        int signRecordDays = countContinuousSignDays(key, now.getDayOfMonth());

        // 3. 计算签到积分
        int rewardPoints = 0;
        switch (signRecordDays) {
            case 7:
                rewardPoints = 10;
                break;
            case 14:
                rewardPoints = 20;
                break;
            case 20:
                rewardPoints = 40;
                break;
        }

        // 4. 保存积分明细记录
        mqHelper.send(
                MqConstants.Exchange.LEARNING_EXCHANGE,
                MqConstants.Key.SIGN_IN,
                SignInMessage.of(userId, rewardPoints + 1)
        );

        // 5. 返回结果
        SignResultVO vo = new SignResultVO();
        vo.setSignDays(signRecordDays);
        vo.setRewardPoints(rewardPoints);
        return vo;
    }

    @Override
    public List<Integer> getSignRecords() {
        // 1. 获取用户ID
        Long userId = UserContext.getUser();
        // 2. 获取当前日期
        LocalDate now = LocalDate.now();
        // 3. 获取key
        String key = RedisConstants.SIGN_RECORD_KEY_PREFIX
                + userId + now.format(DateUtils.SIGN_DATE_SUFFIX_FORMATTER);
        // 4. 获取签到记录
        List<Long> result = redisTemplate.opsForValue().bitField(key,
                BitFieldSubCommands.create().get(BitFieldSubCommands.BitFieldType.unsigned(now.getDayOfMonth()))
                        .valueAt(0));
        if (CollUtils.isEmpty(result)) {
            return CollUtils.emptyList();
        }
        Long signRecords = result.get(0);
        List<Integer> list = new ArrayList<>();
        for (int i = 0; i < now.getDayOfMonth(); i++) {
            if ((signRecords & (1 << i)) != 0) {
                list.add(1);
            } else {
                list.add(0);
            }
        }
        return CollUtils.reverse(list);
    }

    private int countContinuousSignDays(String key, int len) {
        // 1. 获取从当月第一天起的签到记录
        List<Long> result = redisTemplate.opsForValue().bitField(key,
                BitFieldSubCommands.create().get(BitFieldSubCommands.BitFieldType.unsigned(len))
                        .valueAt(0));
        // 2. 计算连续签到天数
        if (CollUtils.isEmpty(result)) {
            return 0;
        }
        int signRecords = result.get(0).intValue();
        int count = 0;
        while((signRecords & 1) == 1) {
            count++;
            signRecords >>>= 1;
        }
        return count;
    }
}
