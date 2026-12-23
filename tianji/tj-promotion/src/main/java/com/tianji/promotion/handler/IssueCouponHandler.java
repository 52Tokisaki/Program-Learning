package com.tianji.promotion.handler;

import com.tianji.promotion.domain.po.Coupon;
import com.tianji.promotion.enums.CouponStatus;
import com.tianji.promotion.service.ICouponService;
import com.xxl.job.core.handler.annotation.XxlJob;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

@Component
@Slf4j
@RequiredArgsConstructor
public class IssueCouponHandler {
    private final ICouponService couponService;

    /*
    * - 由于发放优惠券时已经把大部分操作完成。因此这里只需要更新优惠券状态，从未开始，修改到进行中即可。
    * - 不需要把整张表扫描一遍，只要找到那些处于未开始的，并且发放时间早于当前时间的即可。
    * - 注意利用XXL-JOB的数据分片功能，不要重复处理数据
    * */
    @XxlJob("couponIssueJobHandler")
    public void issueCouponJob() {
        List<Coupon> list = couponService.lambdaQuery()
                .eq(Coupon::getStatus, CouponStatus.UN_ISSUE)
                .le(Coupon::getIssueBeginTime, LocalDateTime.now())
                .list();
        // 修改状态为发放中
        log.info("开始处理优惠券发放任务，共{}条", list.size());
        list.forEach(coupon -> coupon.setStatus(CouponStatus.ISSUING));
        couponService.updateBatchById(list);
    }
}
