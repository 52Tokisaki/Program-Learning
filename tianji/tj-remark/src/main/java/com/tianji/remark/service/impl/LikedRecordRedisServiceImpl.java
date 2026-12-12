package com.tianji.remark.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.tianji.api.dto.remark.LikedTimesDTO;
import com.tianji.common.autoconfigure.mq.RabbitMqHelper;
import com.tianji.common.constants.MqConstants;
import com.tianji.common.utils.CollUtils;
import com.tianji.common.utils.StringUtils;
import com.tianji.common.utils.UserContext;
import com.tianji.remark.constant.RedisConstants;
import com.tianji.remark.domain.dto.LikeRecordFormDTO;
import com.tianji.remark.domain.po.LikedRecord;
import com.tianji.remark.mapper.LikedRecordMapper;
import com.tianji.remark.service.ILikedRecordService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.connection.StringRedisConnection;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * <p>
 * 点赞记录表 服务实现类
 * </p>
 *
 * @author lesama
 * @since 2026-12-11
 */
@Service
@RequiredArgsConstructor
public class LikedRecordRedisServiceImpl extends ServiceImpl<LikedRecordMapper, LikedRecord> implements ILikedRecordService {

    private final RabbitMqHelper mqHelper;
    private final StringRedisTemplate redisTemplate;

    @Override
    public void addLikeRecord(LikeRecordFormDTO recordDTO) {
        // 1. 进行点赞或者取消点赞
        boolean success = recordDTO.getLiked() ? like(recordDTO) : unlike(recordDTO);

        // 2. 判断是否成功，若失败直接返回
        if (!success)  {
            return;
        }

        // 3. 成功，统计点赞数
        String key = RedisConstants.LIKE_BIZ_KEY_PREFIX + recordDTO.getBizId();
        Long count = redisTemplate.opsForSet().size(key);
        if (count == null) {
            return;
        }
        // 4. 将点赞数量存储到缓存中
        redisTemplate.opsForZSet().add(RedisConstants.LIKE_TIMES_KEY_PREFIX + recordDTO.getBizType(),
                recordDTO.getBizId().toString(), count);
    }

    @Override
    public Set<Long> isBizLiked(List<Long> bizIds) {
        // 1. 获取用户信息
        Long userId = UserContext.getUser();

        // 2. 从缓存中获取点赞记录，通过批处理减少网络传输消耗
        List<Object> results = redisTemplate.executePipelined((RedisCallback<?>) connection -> {
            StringRedisConnection src = (StringRedisConnection) connection;
            for (Long bizId : bizIds) {
                String key = RedisConstants.LIKE_BIZ_KEY_PREFIX + bizId;
                src.sIsMember(key, userId.toString());
            }
            return null;
        });

        return IntStream.range(0, bizIds.size())
                .filter(i -> (Boolean) results.get(i))
                .mapToObj(bizIds::get)
                .collect(Collectors.toSet());
    }

    @Override
    public void readLikedTimesAndSendMessage(String bizType, int maxBizSize) {
        // 1. 从缓存中读取并删除点赞数量
        Set<ZSetOperations.TypedTuple<String>> tuples = redisTemplate.opsForZSet().popMin(RedisConstants.LIKE_TIMES_KEY_PREFIX + bizType, maxBizSize);
        if (CollUtils.isEmpty(tuples)) {
            return;
        }
        List<LikedTimesDTO> list = new ArrayList<>(tuples.size());
        for (ZSetOperations.TypedTuple<String> tuple : tuples) {
            String value = tuple.getValue();
            Double score = tuple.getScore();
            if (value == null || score == null) {
                continue;
            }
            list.add(LikedTimesDTO.of(Long.valueOf(value), score.intValue()));
        }
        mqHelper.send(MqConstants.Exchange.LIKE_RECORD_EXCHANGE, MqConstants.Key.LIKED_TIMES_KEY_TEMPLATE + bizType,
                list);
    }

    private boolean unlike(LikeRecordFormDTO recordDTO) {
        String key = RedisConstants.LIKE_BIZ_KEY_PREFIX + recordDTO.getBizId();
        Long result = redisTemplate.opsForSet().remove(key, UserContext.getUser().toString());
        return result != null && result > 0;
    }

    private boolean like(LikeRecordFormDTO recordDTO) {
        // 1. 获取用户信息
        Long userId = UserContext.getUser();

        // 2. 保存点赞记录到缓存
        String key = RedisConstants.LIKE_BIZ_KEY_PREFIX + recordDTO.getBizId();
        Long result = redisTemplate.opsForSet().add(key, userId.toString());
        return result != null && result > 0;
    }
}
