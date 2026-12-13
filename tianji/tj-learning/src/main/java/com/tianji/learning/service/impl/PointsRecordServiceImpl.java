package com.tianji.learning.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.tianji.common.utils.DateUtils;
import com.tianji.learning.domain.po.PointsRecord;
import com.tianji.learning.enums.PointsRecordType;
import com.tianji.learning.mapper.PointsRecordMapper;
import com.tianji.learning.service.IPointsRecordService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

/**
 * <p>
 * 学习积分记录，每个月底清零 服务实现类
 * </p>
 *
 * @author lesama
 * @since 2026-12-13
 */
@Service
public class PointsRecordServiceImpl extends ServiceImpl<PointsRecordMapper, PointsRecord> implements IPointsRecordService {

    @Override
    public void addPointsRecord(Long userId, Integer points, PointsRecordType pointsRecordType) {
        // 1. 获取当天的起始时间
        LocalDateTime now = LocalDateTime.now();
        int maxPoints = pointsRecordType.getMaxPoints();

        // 2. 判断当前积分类型是否存在上限
        int realPoints = points;
        if (maxPoints > 0) {
            // 2.1 若存在上限，则判断当前已获取的积分是否已达到上限
            LocalDateTime begin = DateUtils.beginOfDay(now);
            LocalDateTime end = DateUtils.endOfDay(now);
            // 2.2 计算当前已获取的积分
            Integer currentPoints = getCurrentPointsByTypeAndDate(userId, pointsRecordType, begin, end);
            if (currentPoints >= maxPoints) {
                // 2.3 若已达到上限，则返回
                return;
            }
            // 2.4 计算实际可获取的积分
            if (currentPoints + points > maxPoints) {
                realPoints = maxPoints - currentPoints;
            }
        }
        // 3. 保存积分记录
        PointsRecord pointsRecord = new PointsRecord();
        pointsRecord.setUserId(userId);
        pointsRecord.setPoints(realPoints);
        pointsRecord.setType(pointsRecordType);
        save(pointsRecord);
    }

    private Integer getCurrentPointsByTypeAndDate(Long userId, PointsRecordType pointsRecordType, LocalDateTime begin, LocalDateTime end) {
        QueryWrapper<PointsRecord> wrapper = new QueryWrapper<>();
        wrapper.lambda()
                .eq(PointsRecord::getUserId, userId)
                .eq(PointsRecord::getType, pointsRecordType)
                .between(PointsRecord::getCreateTime, begin, end);
        Integer points = getBaseMapper().queryUserPointsByTypeAndDate(wrapper);
        return points == null ? 0 : points;
    }
}
