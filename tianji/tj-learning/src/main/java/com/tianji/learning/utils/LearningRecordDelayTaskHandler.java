package com.tianji.learning.utils;

import com.tianji.common.utils.JsonUtils;
import com.tianji.common.utils.StringUtils;
import com.tianji.learning.domain.po.LearningLesson;
import com.tianji.learning.domain.po.LearningRecord;
import com.tianji.learning.mapper.LearningRecordMapper;
import com.tianji.learning.service.ILearningLessonService;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.DelayQueue;

@Slf4j
@Component
@RequiredArgsConstructor
public class LearningRecordDelayTaskHandler {

    private final LearningRecordMapper recordMapper;
    private final ILearningLessonService lessonService;
    private final StringRedisTemplate redisTemplate;
    private final DelayQueue<DelayTask<RecordTaskData>> queue = new DelayQueue<>();
    private final static String RECORD_KEY_TEMPLATE = "learning:record:{}";
    private volatile boolean begin = true;

    @PostConstruct
    public void init() {
        CompletableFuture.runAsync(this::handleDelayTask); // 启动延迟任务处理线程
    }

    @PreDestroy
    public void destroy() {
        begin = false;
        log.info("延迟任务处理线程已关闭");
    }

    public void handleDelayTask() {
        while (begin) {
            try {
                // 1. 获取延迟任务
                DelayTask<RecordTaskData> task = queue.take();
                RecordTaskData data = task.getData();

                // 2. 读取Redis缓存
                LearningRecord recordCache = readRecordCache(data.getLessonId(), data.getSectionId());
                if (recordCache == null) {
                    continue;
                }

                // 3. 比较moment
                if (!Objects.equals(data.getMoment(), recordCache.getMoment())) {
                    // 延迟任务中的moment值与Redis缓存中的moment值不一致，说明用户还在持续提交播放进度，放弃旧数据，忽略本次任务
                    continue;
                }

                // 4. moment值一致，将缓存数据同步到数据库，更新学习记录和课表数据
                // 4.1 更新学习记录
                recordCache.setFinished(null); // 避免更新完成状态
                recordMapper.updateById(recordCache);
                // 4.2 更新课表数据
                LearningLesson lesson = new LearningLesson();
                lesson.setId(data.getLessonId());
                lesson.setLatestSectionId(data.getSectionId());
                lesson.setLatestLearnTime(LocalDateTime.now());
                lessonService.updateById(lesson);
            } catch (Exception e) {
                log.error("处理延迟任务失败", e);
                continue;
            }
        }
    }

    public void addLearningRecordTask(LearningRecord record) {
        // 1. 添加数据到Redis缓存
        writeRecordCache(record);

        //2. 提交延迟任务到延迟队列 DelayQueue
        queue.add(new DelayTask<>(new RecordTaskData(record), Duration.ofSeconds(20)));
    }

    public void writeRecordCache(LearningRecord record) {
        log.info("更新学习记录到缓存数据 {}", record);
        try {
            // 1. 创建缓存数据
            RecordCacheData recordCacheData = new RecordCacheData(record);
            String jsonStr = JsonUtils.toJsonStr(recordCacheData);

            // 2. 将缓存数据写入Redis
            String key = StringUtils.format(RECORD_KEY_TEMPLATE, record.getLessonId());
            redisTemplate.opsForHash().put(key, record.getSectionId().toString(), jsonStr);

            // 3. 设置缓存数据的过期时间
            redisTemplate.expire(key, Duration.ofMinutes(1));
        } catch (Exception e) {
            log.error("更新学习记录到缓存数据 {} 失败", record, e);
        }
    }

    public LearningRecord readRecordCache(Long lessonId, Long sectionId) {
        try {
            // 1. 从Redis缓存中读取数据
            String key = StringUtils.format(RECORD_KEY_TEMPLATE, lessonId);
            Object cacheData = redisTemplate.opsForHash().get(key, sectionId.toString());
            if (cacheData == null) {
                return null;
            }
            // 2. 将缓存数据转换为LearningRecord对象
            return JsonUtils.toBean(cacheData.toString(), LearningRecord.class);
        } catch (Exception e) {
            log.error("读取学习记录缓存数据 {} 失败", lessonId, e);
            return null;
        }
    }

    public void cleanRecordCache(Long lessonId, Long sectionId) {
        String key = StringUtils.format(RECORD_KEY_TEMPLATE, lessonId);
        redisTemplate.opsForHash().delete(key, sectionId.toString());
        log.info("清理学习记录缓存数据 {} {}", lessonId, sectionId);
    }

    @Data
    @NoArgsConstructor
    private static class RecordCacheData {
        private Long id;
        private Integer moment;
        private Boolean finished;

        public RecordCacheData(LearningRecord record) {
            this.id = record.getId();
            this.moment = record.getMoment();
            this.finished = record.getFinished();
        }
    }

    @Data
    @NoArgsConstructor
    private static class RecordTaskData {
        private Long lessonId;
        private Long SectionId;
        private Integer moment;

        public RecordTaskData(LearningRecord record) {
            this.lessonId = record.getLessonId();
            this.SectionId = record.getSectionId();
            this.moment = record.getMoment();
        }
    }
}
