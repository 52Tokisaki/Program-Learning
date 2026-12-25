package com.tianji.promotion.utils;

import com.tianji.common.exceptions.BizIllegalException;
import lombok.RequiredArgsConstructor;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;

@Component
@Aspect
@RequiredArgsConstructor
public class MyLockAspect implements Ordered {

    private final MyLockFactory lockFactory;

    @Around("@annotation(myLock)")
    public Object tryLock(ProceedingJoinPoint pjp, MyLock myLock) throws Throwable {
        // 创建锁对象
        RLock lock = lockFactory.getLock(myLock.lockType(), myLock.name());
        // 尝试获取锁
        boolean success = lock.tryLock(myLock.waitTime(), myLock.leaseTime(), myLock.timeUnit());
        // 判断是否获取成功
        if (!success) {
            // 失败，抛出异常
            throw new BizIllegalException("请求太频繁");
        }
        try {
            // 成功，执行业务
            return pjp.proceed();
        } finally {
            // 释放锁
            lock.unlock();
        }
    }

    /**
     * 获取锁的切面类顺序要在事务之前
     */
    @Override
    public int getOrder() {
        return 0;
    }
}
