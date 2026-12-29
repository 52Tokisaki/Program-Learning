package com.tianji.promotion.controller;


import com.tianji.api.dto.promotion.CouponDiscountDTO;
import com.tianji.api.dto.promotion.OrderCourseDTO;
import com.tianji.common.domain.dto.PageDTO;
import com.tianji.common.domain.query.PageQuery;
import com.tianji.promotion.domain.vo.CouponVO;
import com.tianji.promotion.service.IDiscountService;
import com.tianji.promotion.service.IUserCouponService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * <p>
 * 用户领取优惠券的记录，是真正使用的优惠券信息 前端控制器
 * </p>
 *
 * @author lesama
 * @since 2026-12-24
 */
@RestController
@RequestMapping("/user-coupons")
@Api(tags = "用户优惠券管理")
@RequiredArgsConstructor
public class UserCouponController {

    private final IUserCouponService userCouponService;
    private final IDiscountService discountService;

    @PostMapping("/{id}/receive")
    @ApiOperation("用户领取优惠券")
    public void receiveCoupon(@PathVariable Long id) {
        userCouponService.receiveCoupon(id);
    }

    @PostMapping("/{code}/exchange")
    @ApiOperation("用户兑换码领取优惠券")
    public void exchangeCoupon(@PathVariable String code) {
        userCouponService.exchangeCoupon(code);
    }


    @GetMapping("/page")
    @ApiOperation("查询我的优惠券")
    public PageDTO<CouponVO> queryMyCouponsByPage(PageQuery query) {
        return userCouponService.queryMyCouponsByPage(query);
    }

    @PostMapping("/available")
    @ApiOperation("查询可用的优惠券方案")
    public List<CouponDiscountDTO> findDiscountSolutions(@RequestBody List<OrderCourseDTO> orderCourses) {
        return discountService.findDiscountSolutions(orderCourses);
    }
}
