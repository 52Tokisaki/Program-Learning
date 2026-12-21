package com.tianji.learning.handler;

import com.tianji.learning.service.IPointsBoardSeasonService;
import com.tianji.learning.service.IPointsBoardService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Component
@RequiredArgsConstructor
public class PointsBoardPersistentTask {

    private final IPointsBoardSeasonService pointsBoardSeasonService;
    private final IPointsBoardService pointsBoardService;
    // 每月1号凌晨3点执行
    @Scheduled(cron = "0 0 3 1 * ?")
    public void persistentPointsBoard() {
        // 1. 获取当前时间
        LocalDateTime time = LocalDateTime.now().minusMonths(1);
        // 2. 获取当前赛季id
        Integer id = pointsBoardSeasonService.getCurrentSeasonId(time);
        // 3. 建表落库
        pointsBoardService.createPointsBoardTable(id);
    }
}
