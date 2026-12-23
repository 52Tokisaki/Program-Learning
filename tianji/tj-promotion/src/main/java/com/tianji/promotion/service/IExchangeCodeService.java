package com.tianji.promotion.service;

import com.tianji.promotion.domain.po.Coupon;
import com.tianji.promotion.domain.po.ExchangeCode;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * <p>
 * 兑换码 服务类
 * </p>
 *
 * @author lesama
 * @since 2026-12-21
 */
public interface IExchangeCodeService extends IService<ExchangeCode> {

    void generateExchangeCodes(Coupon coupon);
}
