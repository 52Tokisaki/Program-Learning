package com.tianji.promotion.controller;


import com.tianji.common.domain.dto.PageDTO;
import com.tianji.promotion.domain.dto.CouponFormDTO;
import com.tianji.promotion.domain.dto.CouponIssueFormDTO;
import com.tianji.promotion.domain.query.CouponQuery;
import com.tianji.promotion.domain.vo.CouponDetailVO;
import com.tianji.promotion.domain.vo.CouponPageVO;
import com.tianji.promotion.domain.vo.CouponVO;
import com.tianji.promotion.service.ICouponService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;
import java.util.List;

/**
 * <p>
 * 优惠券的规则信息 前端控制器
 * </p>
 *
 * @author lesama
 * @since 2026-12-21
 */
@RestController
@RequestMapping("/coupons")
@RequiredArgsConstructor
@Api(tags = "优惠券相关接口")
public class CouponController {

    private final ICouponService couponService;

    @PostMapping
    @ApiOperation("创建优惠券")
    public void saveCoupons(@RequestBody @Valid CouponFormDTO dto) {
        couponService.saveCoupons(dto);
    }

    @GetMapping("/page")
    @ApiOperation("分页查询优惠券")
    public PageDTO<CouponPageVO> queryCouponsByPage(CouponQuery query) {
        return couponService.queryCouponsByPage(query);
    }

    @GetMapping("/{id}")
    @ApiOperation("查询优惠券详情")
    public CouponDetailVO queryCouponDetailById(@PathVariable("id") Long id) {
        return couponService.queryCouponDetailById(id);
    }

    @PutMapping("/{id}")
    @ApiOperation("更新优惠券")
    public void updateCoupon(@PathVariable("id") Long id, @RequestBody @Valid CouponFormDTO dto) {
        couponService.updateCoupon(id, dto);
    }

    @DeleteMapping("/{id}")
    @ApiOperation("删除优惠券")
    public void deleteCoupon(@PathVariable("id") Long id) {
        couponService.deleteCoupon(id);
    }

    @PutMapping("/{id}/issue")
    @ApiOperation("发放优惠券")
    public void beginIssue(@PathVariable("id") Long id, @RequestBody CouponIssueFormDTO dto) {
        couponService.beginIssue(id, dto);
    }

    @PutMapping("/{id}/pause")
    @ApiOperation("暂停优惠券")
    public void pauseIssue(@PathVariable("id") Long id) {
        couponService.pauseIssue(id);
    }

    @GetMapping("/list")
    @ApiOperation("查询发放中的优惠券列表")
    public List<CouponVO> queryIssuingCoupons() {
        return couponService.queryIssuingCoupons();
    }
}
