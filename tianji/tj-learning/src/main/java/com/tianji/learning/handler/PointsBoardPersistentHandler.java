package com.tianji.learning.handler;

import com.tianji.common.utils.CollUtils;
import com.tianji.common.utils.DateUtils;
import com.tianji.learning.constants.RedisConstants;
import com.tianji.learning.domain.po.PointsBoard;
import com.tianji.learning.service.IPointsBoardSeasonService;
import com.tianji.learning.service.IPointsBoardService;
import com.tianji.learning.utils.TableInfoContext;
import com.xxl.job.core.context.XxlJobHelper;
import com.xxl.job.core.handler.annotation.XxlJob;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

@Component
@RequiredArgsConstructor
public class PointsBoardPersistentHandler {

    private final IPointsBoardSeasonService pointsBoardSeasonService;
    private final IPointsBoardService pointsBoardService;
    private final StringRedisTemplate redisTemplate;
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
    @XxlJob("savePointsBoard2DB")
    public void savePointsBoard2DB() {
        // 1. 获取当前时间
        LocalDateTime time = LocalDateTime.now().minusMonths(1);

        // 2. 计算动态表名
        Integer season = pointsBoardSeasonService.getCurrentSeasonId(time);
        TableInfoContext.setInfo("points_board_" + season);

        // 3. 保存数据
        String key = RedisConstants.POINTS_BOARD_KEY_PREFIX + time.format(DateUtils.POINTS_BOARD_SUFFIX_FORMATTER);
        int index = XxlJobHelper.getShardIndex();
        int total = XxlJobHelper.getShardTotal();
        int pageNo = index + 1;
        int pageSize = 5;
        while(true) {
            // 3.1 查询数据
            List<PointsBoard> pointsBoardList = pointsBoardService.queryCurrentBoardList(key, pageNo, pageSize);
            if (CollUtils.isEmpty(pointsBoardList)) {
                break;
            }
            // 3.2 保存数据
            pointsBoardList.forEach(pointsBoard -> {
                pointsBoard.setId(pointsBoard.getRank().longValue());
                pointsBoard.setRank(null);
            });
            pointsBoardService.saveBatch(pointsBoardList);
            pageNo += total; // 分页增加分片数
        }
        // 4. 移除表名
        TableInfoContext.remove();
    }

    @XxlJob("clearPointsBoardFromRedis")
    public void clearPointsBoardFromRedis() {
        // 1. 获取当前时间
        LocalDateTime time = LocalDateTime.now().minusMonths(1);
        String key = RedisConstants.POINTS_BOARD_KEY_PREFIX + time.format(DateUtils.POINTS_BOARD_SUFFIX_FORMATTER);

        // 2. 异步删除数据
        redisTemplate.unlink(key);
    }
}
