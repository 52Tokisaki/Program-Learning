package com.tianji.learning.utils;

import lombok.extern.slf4j.Slf4j;

import java.time.Duration;
import java.util.concurrent.DelayQueue;

import static org.junit.jupiter.api.Assertions.*;

@Slf4j
class DelayTaskTest {

    public static void main(String[] args) throws InterruptedException {
        DelayQueue<DelayTask<String>> delayQueue = new DelayQueue<>();
        log.info("初始化延迟队列");
        delayQueue.add(new DelayTask<>("test3", Duration.ofSeconds(3)));
        delayQueue.add(new DelayTask<>("test1", Duration.ofSeconds(1)));
        delayQueue.add(new DelayTask<>("test2", Duration.ofSeconds(2)));
        while(true) {
            DelayTask<String> take = delayQueue.take();
            log.info("获取延迟任务: {}", take.getData());
        }
    }
}