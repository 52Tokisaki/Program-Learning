package com.tianji.promotion.utils;

import com.tianji.common.utils.BooleanUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.concurrent.TimeUnit;

@RequiredArgsConstructor
public class RedisLock {

    private final String key;
    private final StringRedisTemplate redisTemplate;

    /**
     * 尝试获取分布式锁
     *
     * @param leaseTime 锁的持有时间
     * @param timeUnit  时间单位
     * @return 是否获取成功
     */
    public boolean tryLock(long leaseTime, TimeUnit timeUnit) {
        String value = Thread.currentThread().getName();
        Boolean success = redisTemplate.opsForValue().setIfAbsent(key, value, leaseTime, timeUnit);
        return BooleanUtils.isTrue(success);
    }

    /**
     * 释放分布式锁
     */
    public void unlock() {
        redisTemplate.delete(key);
    }
}
