package com.tianji.promotion.service.impl;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tianji.common.autoconfigure.mq.RabbitMqHelper;
import com.tianji.common.autoconfigure.redisson.annotations.Lock;
import com.tianji.common.constants.MqConstants;
import com.tianji.common.domain.dto.PageDTO;
import com.tianji.common.domain.query.PageQuery;
import com.tianji.common.exceptions.BadRequestException;
import com.tianji.common.exceptions.BizIllegalException;
import com.tianji.common.utils.BeanUtils;
import com.tianji.common.utils.CollUtils;
import com.tianji.common.utils.NumberUtils;
import com.tianji.common.utils.UserContext;
import com.tianji.promotion.constants.PromotionConstant;
import com.tianji.promotion.domain.dto.UserCouponDTO;
import com.tianji.promotion.domain.po.Coupon;
import com.tianji.promotion.domain.po.ExchangeCode;
import com.tianji.promotion.domain.po.UserCoupon;
import com.tianji.promotion.domain.vo.CouponVO;
import com.tianji.promotion.enums.ExchangeCodeStatus;
import com.tianji.promotion.mapper.CouponMapper;
import com.tianji.promotion.mapper.UserCouponMapper;
import com.tianji.promotion.service.IExchangeCodeService;
import com.tianji.promotion.service.IUserCouponService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.tianji.promotion.utils.CodeUtil;
import com.tianji.promotion.utils.MyLock;
import com.tianji.promotion.utils.RedisLock;
import lombok.RequiredArgsConstructor;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.aop.framework.AopContext;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static com.tianji.promotion.constants.PromotionConstant.*;

/**
 * <p>
 * 用户领取优惠券的记录，是真正使用的优惠券信息 服务实现类
 * </p>
 *
 * @author lesama
 * @since 2026-12-24
 */
@Service
@RequiredArgsConstructor
public class UserCouponServiceImpl extends ServiceImpl<UserCouponMapper, UserCoupon> implements IUserCouponService {

    private final CouponMapper couponMapper;
    private final IExchangeCodeService exchangeCodeService;
    private final StringRedisTemplate redisTemplate;
    private final RedissonClient redissonClient;
    private final RabbitMqHelper mqHelper;

    private static final RedisScript<Long> RECEIVE_COUPON_SCRIPT;
    private static final RedisScript<String> EXCHANGE_COUPON_SCRIPT;

    static {
        RECEIVE_COUPON_SCRIPT = RedisScript.of(new ClassPathResource("lua/receive_coupon.lua"), Long.class);
        EXCHANGE_COUPON_SCRIPT = RedisScript.of(new ClassPathResource("lua/exchange_coupon.lua"), String.class);
    }

//    @Lock(name = "lock:coupon:#{couponId}")
    // 使用LUA脚本后无需加锁也是线程安全的
    @Override
    public void receiveCoupon(Long couponId) {
        /*// 1. 查询优惠券，判断是否存在
        Coupon coupon = queryCouponByCache(couponId); // 从缓存中查询优惠券
//        Coupon coupon = couponMapper.selectById(couponId);
        if (coupon == null) {
            throw new BadRequestException("优惠券不存在");
        }
        // 2. 判断优惠券是否可以正常领取
        LocalDateTime now = LocalDateTime.now();
        if (now.isBefore(coupon.getIssueBeginTime()) || now.isAfter(coupon.getIssueEndTime())) {
            throw new BadRequestException("优惠券不在可领取时间");
        }

        // 3. 库存是否充足
//        if (coupon.getIssueNum() >= coupon.getTotalNum()) {
        if (coupon.getTotalNum() <= 0) {
            throw new BadRequestException("优惠券库存不足");
        }

        // 4. 是否超出用户限领数量
        String key = PromotionConstant.USER_COUPON_CACHE_KEY_PREFIX + couponId;
        Long userId = UserContext.getUser();
        Long count = redisTemplate.opsForHash().increment(key, userId.toString(), 1);
        if (count > coupon.getUserLimit()) {
            throw new BadRequestException("优惠券已达到最大领取数量");
        }
        // 5. 扣减优惠券库存
        redisTemplate.opsForHash().increment(PromotionConstant.COUPON_CACHE_KEY_PREFIX + couponId, "totalNum", -1);
*/
        // 1.执行LUA脚本，判断结果
        // 1.1.准备参数
        String key1 = COUPON_CACHE_KEY_PREFIX + couponId;
        String key2 = USER_COUPON_CACHE_KEY_PREFIX + couponId;
        Long userId = UserContext.getUser();
        // 1.2.执行脚本
        Long r = redisTemplate.execute(RECEIVE_COUPON_SCRIPT, List.of(key1, key2), userId.toString());
        int result = NumberUtils.null2Zero(r).intValue();
        if (result != 0) {
            // 结果大于0，说明出现异常
            throw new BizIllegalException(RECEIVE_COUPON_ERROR_MSG[result - 1]);
        }
        // 6. 发送mq消息
        UserCouponDTO userCouponDTO = new UserCouponDTO();
        userCouponDTO.setUserId(userId);
        userCouponDTO.setCouponId(couponId);
        mqHelper.send(MqConstants.Exchange.PROMOTION_EXCHANGE, MqConstants.Key.COUPON_RECEIVE, userCouponDTO);
        /*synchronized (userId.toString().intern()) {
            IUserCouponService userCouponServiceProxy = (IUserCouponService) AopContext.currentProxy();
            userCouponServiceProxy.checkAndCreateUserCoupon(userId, coupon); // 使用代理对象调用事务方法开启事务
        }*/
//        String key = "lock:coupon:uid" + userId;
        /*// 创建锁对象
        RedisLock redisLock = new RedisLock(key, redisTemplate);
        // 尝试获取锁
        boolean isLock = redisLock.tryLock(5, TimeUnit.SECONDS);
        if (!isLock) {
            // 获取锁失败
            throw new BizIllegalException("请求太频繁");
        }
        try {
            // 获取锁成功
            IUserCouponService userCouponServiceProxy = (IUserCouponService) AopContext.currentProxy();
            userCouponServiceProxy.checkAndCreateUserCoupon(userId, coupon); // 使用代理对象调用事务方法开启事务
        } finally {
            // 释放锁
            redisLock.unlock();
        }*/
        /*// 获取锁对象，指定锁名称
        RLock redisLock = redissonClient.getLock(key);
        // 尝试获取锁
        boolean isLock = redisLock.tryLock();
        if (!isLock) {
            // 获取锁失败
            throw new BizIllegalException("请求太频繁");
        }
        try {
            // 获取锁成功
            IUserCouponService userCouponServiceProxy = (IUserCouponService) AopContext.currentProxy();
            userCouponServiceProxy.checkAndCreateUserCoupon(userId, coupon); // 使用代理对象调用事务方法开启事务
        } finally {
            // 释放锁
            redisLock.unlock();
        }*/
        /*IUserCouponService userCouponServiceProxy = (IUserCouponService) AopContext.currentProxy();
        userCouponServiceProxy.checkAndCreateUserCoupon(userId, coupon); // 使用代理对象调用事务方法开启事务*/
    }

    private Coupon queryCouponByCache(Long couponId) {
        String key = COUPON_CACHE_KEY_PREFIX + couponId;
        Map<Object, Object> entries = redisTemplate.opsForHash().entries(key);
        if (CollUtils.isEmpty(entries)) {
            return null;
        }
        return BeanUtils.toBean(entries, Coupon.class);
    }

    @Transactional
    @Override
    public void checkAndCreateUserCoupon(UserCouponDTO userCouponDTO) {
        Long couponId = userCouponDTO.getCouponId();
        Long userId = userCouponDTO.getUserId();
        Coupon coupon = couponMapper.selectById(couponId);

        // 5. 更新优惠券已发放数量 + 1
        couponMapper.increIssueCoupon(couponId);

        // 6. 新增用户优惠券
        UserCoupon userCoupon = new UserCoupon();
        userCoupon.setUserId(userId);
        userCoupon.setCouponId(couponId);
        LocalDateTime termBeginTime = coupon.getTermBeginTime();
        LocalDateTime termEndTime = coupon.getTermEndTime();
        if (termBeginTime == null) {
            LocalDateTime now = LocalDateTime.now();
            userCoupon.setTermBeginTime(now);
            userCoupon.setTermEndTime(now.plusDays(coupon.getTermDays()));
        } else {
            userCoupon.setTermBeginTime(termBeginTime);
            userCoupon.setTermEndTime(termEndTime);
        }
        save(userCoupon);
        // 测试事务
//        throw new RuntimeException("测试");
        int serialNum = userCouponDTO.getSerialNum();
        if (serialNum > 0) {
            // 兑换码标记为已使用
            exchangeCodeService.lambdaUpdate()
                    .set(ExchangeCode::getStatus, ExchangeCodeStatus.USED)
                    .set(ExchangeCode::getUserId, userId)
                    .eq(ExchangeCode::getId, serialNum).update();
        }
    }

//    @Lock(name = "lock:exchange:code:#{code}")
    // 使用LUA脚本后无需加锁也是线程安全的
    @Transactional
    @Override
    public void exchangeCoupon(String code) {
        // 1. 校验并解析兑换码
        long serialNum = CodeUtil.parseCode(code);
        // 2.执行LUA脚本
        Long userId = UserContext.getUser();
        String result = redisTemplate.execute(
                EXCHANGE_COUPON_SCRIPT,
                List.of(COUPON_CODE_MAP_KEY, COUPON_RANGE_KEY),
                String.valueOf(serialNum), String.valueOf(serialNum + 5000), userId.toString());
        long r = NumberUtils.parseLong(result);
        if (r < 10) {
            // 异常结果应该是在1~5之间
            throw new BizIllegalException(EXCHANGE_COUPON_ERROR_MSG[(int) (r - 1)]);
        }

        /*// 2. 通过位图判断兑换码是否被使用 通过SETBIT KEY 的返回值判断是否使用，保证线程安全
        boolean exchanged = exchangeCodeService.updateExchangeMark(serialNum, true);
        if (exchanged) {
            throw new BadRequestException("兑换码已使用");
        }

        try {
            // 3. 查询兑换码
//            ExchangeCode exchangeCode = exchangeCodeService.getById(serialNum);
            Long couponId = exchangeCodeService.exchangeTargetId(serialNum);
            if (couponId == null) {
                throw new BizIllegalException("兑换码不存在");
            }
            Coupon coupon = queryCouponByCache(couponId); // 从缓存中查询优惠券
            if (coupon == null) {
                throw new BizIllegalException("优惠券不存在");
            }
            // 4. 检查优惠券有效期
            LocalDateTime now = LocalDateTime.now();
            if (now.isBefore(coupon.getIssueBeginTime()) || now.isAfter(coupon.getIssueEndTime())) {
                throw new BizIllegalException("优惠券未开始或已结束");
            }
            // 5. 校验每人限领数量
            Long userId = UserContext.getUser();
            Long count = redisTemplate.opsForHash().increment(PromotionConstant.USER_COUPON_CACHE_KEY_PREFIX + couponId, userId.toString(), 1);
            if (count > coupon.getUserLimit()) {
                throw new BizIllegalException("优惠券已达到最大领取数量");
            }*/
            // 6. 发送mq消息
            UserCouponDTO userCouponDTO = new UserCouponDTO();
            userCouponDTO.setUserId(userId);
//            userCouponDTO.setCouponId(couponId);
            userCouponDTO.setCouponId(r);
            userCouponDTO.setSerialNum((int) serialNum);
            mqHelper.send(MqConstants.Exchange.PROMOTION_EXCHANGE, MqConstants.Key.COUPON_RECEIVE, userCouponDTO);
            /*if (exchangeCode == null) {
                throw new BizIllegalException("兑换码不存在");
            }
            LocalDateTime now = LocalDateTime.now();
            if (now.isAfter(exchangeCode.getExpiredTime())) {
                throw new BizIllegalException("兑换码已过期");
            }
            exchangeCodeService.lambdaUpdate()
                    .set(ExchangeCode::getStatus, ExchangeCodeStatus.USED)
                    .set(ExchangeCode::getUserId, UserContext.getUser())
                    .eq(ExchangeCode::getId, serialNum).update();

            // 4. 校验优惠券并更新状态
            Long couponId = exchangeCode.getExchangeTargetId();
            Coupon coupon = couponMapper.selectById(couponId);*/
//            Long userId = UserContext.getUser();
//            checkAndCreateUserCoupon(userId, coupon);
//        } catch (Exception e) {
//            // 若兑换码使用失败，则重置位图中的使用状态
//            exchangeCodeService.updateExchangeMark(serialNum, false);
//            throw e;
//        }
    }

    @Override
    public PageDTO<CouponVO> queryMyCouponsByPage(PageQuery query) {
        Long userId = UserContext.getUser();
        Page<UserCoupon> page = lambdaQuery()
                .eq(UserCoupon::getUserId, userId)
                .page(query.toMpPageDefaultSortByCreateTimeDesc());
        List<UserCoupon> records = page.getRecords();
        if (CollUtils.isEmpty(records)) {
            return PageDTO.empty(page);
        }
        List<Long> couponIdList = records.stream().map(UserCoupon::getCouponId).collect(Collectors.toList());
        List<Coupon> coupons = couponMapper.selectBatchIds(couponIdList);
        List<CouponVO> couponVOS = BeanUtils.copyList(coupons, CouponVO.class);
        return PageDTO.of(page, couponVOS);
    }
}
