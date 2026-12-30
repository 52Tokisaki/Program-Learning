package com.tianji.promotion.service.impl;

import com.tianji.api.dto.promotion.CouponDiscountDTO;
import com.tianji.api.dto.promotion.OrderCourseDTO;
import com.tianji.common.utils.CollUtils;
import com.tianji.common.utils.UserContext;
import com.tianji.promotion.domain.po.Coupon;
import com.tianji.promotion.domain.po.CouponScope;
import com.tianji.promotion.mapper.UserCouponMapper;
import com.tianji.promotion.service.ICouponScopeService;
import com.tianji.promotion.service.IDiscountService;
import com.tianji.promotion.strategy.discount.Discount;
import com.tianji.promotion.strategy.discount.DiscountStrategy;
import com.tianji.promotion.utils.PermuteUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class DiscountServiceImpl implements IDiscountService {

    private final UserCouponMapper userCouponMapper;
    private final ICouponScopeService scopeService;
    private final Executor discountSolutionExecutor;

    @Override
    public List<CouponDiscountDTO> findDiscountSolutions(List<OrderCourseDTO> orderCourses) {
        // 1. 查询我的优惠券
        List<Coupon> coupons = userCouponMapper.queryMyCoupons(UserContext.getUser());
        // 2. 粗筛可用的优惠券
        // 2.1 计算当前课程订单的总价
        int totalAmount = orderCourses.stream().mapToInt(OrderCourseDTO::getPrice).sum();
        // 2.2 根据课程总价初步过滤可以使用的优惠券
        List<Coupon> availableCoupons = coupons.stream().filter(coupon -> DiscountStrategy.getDiscount(coupon.getDiscountType()).canUse(totalAmount, coupon)).collect(Collectors.toList());
        // 3. 细筛
        // 3.1 根据课程分类细筛可用的优惠券
        Map<Coupon, List<OrderCourseDTO>> avaliableCouponMap = findAvailableCoupon(availableCoupons, orderCourses);
        if (CollUtils.isEmpty(avaliableCouponMap)) {
            return CollUtils.emptyList();
        }
        // 3.2 对细筛后的优惠券进行排列组合
        availableCoupons = new ArrayList<>(avaliableCouponMap.keySet()); // 细筛后的优惠券集合
        List<List<Coupon>> solutions = PermuteUtil.permute(availableCoupons);
        // 3.3 添加单券的方案
        for (Coupon coupon : availableCoupons) {
            solutions.add(List.of(coupon));
        }
        // 4.计算方案的优惠明细
        List<CouponDiscountDTO> list = Collections.synchronizedList(new ArrayList<>(solutions.size()));
        // 4.1 定义闭锁
        CountDownLatch countDownLatch = new CountDownLatch(solutions.size());
        for (List<Coupon> solution : solutions) {
            // 4.2 异步计算
            CompletableFuture.supplyAsync(() ->
                calculateSolutionDiscount(avaliableCouponMap, orderCourses, solution), discountSolutionExecutor)
                .thenAccept(dto -> {
                    // 4.3 提交计算结果
                    list.add(dto);
                    countDownLatch.countDown();
                });
        }
        // 4.4 等待运算结束
        try {
            countDownLatch.await(1, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            log.error("计算优惠方案被中断： {}", e.getMessage());
        }
        // 5. 筛选最优解
        return findBestSolution(list);
    }

    private List<CouponDiscountDTO> findBestSolution(List<CouponDiscountDTO> list) {
        // 1. 准备map记录最优解
        Map<String, CouponDiscountDTO> moreDiscountMap = new HashMap<>();
        Map<Integer, CouponDiscountDTO> lessCouponMap = new HashMap<>();
        // 2. 遍历，筛选最优解
        for (CouponDiscountDTO solution : list) {
            // 2.1 计算当前方案的id组合
            String idCombination = solution.getIds().stream().sorted().map(String::valueOf).collect(Collectors.joining(","));

            // 2.2 比较用券相同时，优惠金额是否最大
            CouponDiscountDTO best = moreDiscountMap.get(idCombination);
            if (best != null && best.getDiscountAmount() >= solution.getDiscountAmount()) {
                continue; // 当前方案优惠金额小于等于已记录的最优方案，跳过
            }

            // 2.3 比较金额相同时，用券数量是否最少
            best = lessCouponMap.get(solution.getDiscountAmount());
            int size = solution.getIds().size();
            if (size > 1 && best != null && best.getIds().size() <= size) {
                continue; // 当前方案用券数量大于等于已记录的最优方案，跳过
            }
            // 2.4 更新最优解map
            moreDiscountMap.put(idCombination, solution);
            lessCouponMap.put(solution.getDiscountAmount(), solution);
        }
        // 3. 求交集
        Collection<CouponDiscountDTO> bestSolutions = CollUtils.intersection(moreDiscountMap.values(), lessCouponMap.values());
        // 4. 排序，按优惠金额降序返回
        return bestSolutions.stream().sorted(Comparator.comparingInt(CouponDiscountDTO::getDiscountAmount).reversed()).collect(Collectors.toList());
    }

    private CouponDiscountDTO calculateSolutionDiscount
            (Map<Coupon, List<OrderCourseDTO>> couponMap, List<OrderCourseDTO> courses, List<Coupon> solution) {
        // 1.初始化DTO
        CouponDiscountDTO dto = new CouponDiscountDTO();
        // 2.初始化折扣明细的映射
        Map<Long, Integer> detailMap = courses.stream().collect(Collectors.toMap(OrderCourseDTO::getId, oc -> 0));
        // 3.计算折扣
        for (Coupon coupon : solution) {
            // 3.1.获取优惠券限定范围对应的课程
            List<OrderCourseDTO> availableCourses = couponMap.get(coupon);
            // 3.2.计算课程总价(课程原价 - 折扣明细)
            int totalAmount = availableCourses.stream().mapToInt(oc -> oc.getPrice() - detailMap.get(oc.getId())).sum();
            // 3.3.判断是否可用
            Discount discount = DiscountStrategy.getDiscount(coupon.getDiscountType());
            if (!discount.canUse(totalAmount, coupon)) {
                // 券不可用，跳过
                continue;
            }
            // 3.4.计算优惠金额
            int discountAmount = discount.calculateDiscount(totalAmount, coupon);
            // 3.5.计算优惠明细
            calculateDiscountDetails(detailMap, availableCourses, totalAmount, discountAmount);
            // 3.6.更新DTO数据
            dto.getIds().add(coupon.getId());
            dto.getRules().add(discount.getRule(coupon));
            dto.setDiscountAmount(dto.getDiscountAmount() + discountAmount);
        }
        return dto;
    }

    private void calculateDiscountDetails(
            Map<Long, Integer> detailMap, List<OrderCourseDTO> courses, int totalAmount, int discountAmount) {
        int times = 0;
        int remainDiscount = discountAmount;
        for (OrderCourseDTO course : courses) {
            times++;
            int discount = 0;
            if (times == courses.size()) {
                // 最后一个课程，折扣明细为剩余
                discount = remainDiscount;
            } else {
                // 计算折扣明细（课程价格在总价中占的比例，乘以总的折扣）
                discount = discountAmount * course.getPrice() / totalAmount;
                remainDiscount -= discount;
            }
            // 更新折扣明细
            detailMap.put(course.getId(), discount + detailMap.get(course.getId()));
        }
    }

    private Map<Coupon, List<OrderCourseDTO>> findAvailableCoupon(List<Coupon> coupons, List<OrderCourseDTO> orderCourses) {
        Map<Coupon, List<OrderCourseDTO>> map = new HashMap<>(coupons.size());
        for (Coupon coupon : coupons) {
            List<OrderCourseDTO> availableCourses = orderCourses;
            if (coupon.getSpecific()) {
                // 若当前券限定了使用的课程范围
                List<CouponScope> scopes = scopeService.lambdaQuery().eq(CouponScope::getCouponId, coupon.getId()).list();
                Set<Long> cataIds = scopes.stream().map(CouponScope::getBizId).collect(Collectors.toSet());
                availableCourses = availableCourses.stream().filter(course -> cataIds.contains(course.getCateId())).collect(Collectors.toList());
            }
            if (CollUtils.isEmpty(availableCourses)) {
                // 没有任何可用的课程，过滤掉该优惠券
                continue;
            }
            map.put(coupon, availableCourses);
        }
        return map;
    }
}
