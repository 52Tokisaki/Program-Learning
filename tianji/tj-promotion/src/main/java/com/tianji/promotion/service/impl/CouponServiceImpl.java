package com.tianji.promotion.service.impl;

import com.tianji.common.exceptions.BadRequestException;
import com.tianji.common.utils.BeanUtils;
import com.tianji.common.utils.CollUtils;
import com.tianji.promotion.domain.dto.CouponFormDTO;
import com.tianji.promotion.domain.po.Coupon;
import com.tianji.promotion.domain.po.CouponScope;
import com.tianji.promotion.mapper.CouponMapper;
import com.tianji.promotion.service.ICouponScopeService;
import com.tianji.promotion.service.ICouponService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

/**
 * <p>
 * 优惠券的规则信息 服务实现类
 * </p>
 *
 * @author lesama
 * @since 2026-12-21
 */
@Service
@RequiredArgsConstructor
public class CouponServiceImpl extends ServiceImpl<CouponMapper, Coupon> implements ICouponService {

    private final ICouponScopeService couponScopeService;

    @Override
    public void saveCoupons(CouponFormDTO dto) {
        Coupon po = BeanUtils.copyProperties(dto, Coupon.class);
        save(po);

        // 未限定作用范围，则直接返回
        if (!dto.getSpecific()) {
            return;
        }
        List<Long> scopes = dto.getScopes();
        if (CollUtils.isEmpty(scopes)) {
            throw new BadRequestException("优惠券使用范围不能为空");
        }
        List<CouponScope> list = scopes.stream().map(bizId ->
                new CouponScope().setCouponId(po.getId()).setBizId(bizId))
                .collect(Collectors.toList());
        couponScopeService.saveBatch(list);
    }
}
