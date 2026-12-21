package com.tianji.learning.handler;

import com.tianji.learning.service.IPointsBoardSeasonService;
import com.tianji.learning.service.IPointsBoardService;
import com.xxl.job.core.handler.annotation.XxlJob;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Component
@RequiredArgsConstructor
public class PointsBoardPersistentHandler {

    private final IPointsBoardSeasonService pointsBoardSeasonService;
    private final IPointsBoardService pointsBoardService;
    // 每月1号凌晨3点执行
    @XxlJob("createTableJob")
    public void persistentPointsBoard() {
        // 1. 获取当前时间
        LocalDateTime time = LocalDateTime.now().minusMonths(1);
        // 2. 获取当前赛季id
        Integer id = pointsBoardSeasonService.getCurrentSeasonId(time);
        if (id == null) {
            return;
        }
        // 3. 建表落库
        pointsBoardService.createPointsBoardTable(id);
    }
}
