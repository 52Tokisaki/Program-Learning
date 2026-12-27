package com.tianji.promotion.constants;

public interface PromotionConstant {
    String COUPON_CODE_SERIAL_KEY = "coupon:code:serial";
    String COUPON_CODE_MAP_KEY = "coupon:code:map";
    String COUPON_RANGE_KEY = "coupon:range";
    String COUPON_CACHE_KEY_PREFIX = "prs:coupon:";
    String USER_COUPON_CACHE_KEY_PREFIX = "prs:user:coupon:";
    String[] RECEIVE_COUPON_ERROR_MSG = {"优惠券不存在", "优惠券已过期", "优惠券已领取完毕", "用户已领取该优惠券"};
    String[] EXCHANGE_COUPON_ERROR_MSG = {"兑换码已使用", "兑换码不存在", "优惠券不存在", "兑换码不在时间范围内", "用户已领取该兑换码"};
}
