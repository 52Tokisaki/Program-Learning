package com.tianji.promotion.service.impl;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tianji.common.domain.dto.PageDTO;
import com.tianji.common.utils.BeanUtils;
import com.tianji.common.utils.CollUtils;
import com.tianji.promotion.domain.po.Coupon;
import com.tianji.promotion.domain.po.ExchangeCode;
import com.tianji.promotion.domain.query.query.ExchangeCodeQuery;
import com.tianji.promotion.domain.vo.ExchangeCodeVO;
import com.tianji.promotion.enums.ExchangeCodeStatus;
import com.tianji.promotion.mapper.ExchangeCodeMapper;
import com.tianji.promotion.service.IExchangeCodeService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.tianji.promotion.utils.CodeUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.BoundValueOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static com.tianji.promotion.constants.PromotionConstant.*;

/**
 * <p>
 * 兑换码 服务实现类
 * </p>
 *
 * @author lesama
 * @since 2026-12-21
 */
@Service
@Slf4j
public class ExchangeCodeServiceImpl extends ServiceImpl<ExchangeCodeMapper, ExchangeCode> implements IExchangeCodeService {

    private final StringRedisTemplate redisTemplate;
    private BoundValueOperations<String, String> serialOps;

    public ExchangeCodeServiceImpl(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
        this.serialOps = redisTemplate.boundValueOps(COUPON_CODE_SERIAL_KEY);
    }

    @Async("generateExchangeCodeExecutor")
    @Override
    public void generateExchangeCodes(Coupon coupon) {
        Integer totalNum = coupon.getTotalNum();
        log.info("Generating exchange codes for coupon: {}", coupon.getId());
        // 1. 从Redis获取自增id
        Long result = serialOps.increment(totalNum);
        if (result == null) {
            throw new RuntimeException("Failed to generate exchange codes");
        }
        int maxSerialNum = result.intValue();

        // 2. 生成兑换码
        List<ExchangeCode> list = new ArrayList<>(totalNum);
        for (int serialNum = maxSerialNum - totalNum + 1; serialNum <= maxSerialNum; serialNum++) {
            String code = CodeUtil.generateCode(serialNum, coupon.getId());
            ExchangeCode exchangeCode = new ExchangeCode();
            exchangeCode.setId(serialNum);
            exchangeCode.setCode(code);
            exchangeCode.setExchangeTargetId(coupon.getId());
            exchangeCode.setExpiredTime(coupon.getIssueEndTime());
            list.add(exchangeCode);
        }

        // 3. 保存数据库
        saveBatch(list);

        // 4. 将当前兑换码的最大序列号写入Redis
        redisTemplate.opsForZSet().add(COUPON_RANGE_KEY, String.valueOf(coupon.getId()), maxSerialNum);
    }

    @Override
    public PageDTO<ExchangeCodeVO> queryExchangeCodeByPage(ExchangeCodeQuery query) {
        Long couponId = query.getCouponId();
        Integer status = query.getStatus();
        Page<ExchangeCode> page = lambdaQuery()
                .eq(ExchangeCode::getExchangeTargetId, couponId)
                .eq(ExchangeCode::getStatus, status)
                .page(query.toMpPage());
        List<ExchangeCode> records = page.getRecords();
        if (CollUtils.isEmpty(records)) {
            return PageDTO.empty(page);
        }
        return PageDTO.of(page, BeanUtils.copyList(records, ExchangeCodeVO.class));
    }

    @Override
    public boolean updateExchangeMark(long serialNum, boolean mark) {
        Boolean result = redisTemplate.opsForValue().setBit(COUPON_CODE_MAP_KEY, serialNum, mark);
        return result != null && result;
    }

    @Override
    public Long exchangeTargetId(long serialNum) {
        Set<String> results = redisTemplate.opsForZSet().rangeByScore(COUPON_RANGE_KEY, serialNum, serialNum + 5000, 0, 1);
        if (CollUtils.isEmpty(results)) {
            return null;
        }
        String next = results.iterator().next();
        return Long.parseLong(next);
    }
}
