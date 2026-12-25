package com.tianji.promotion.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tianji.api.client.course.CategoryClient;
import com.tianji.api.dto.course.CategoryBasicDTO;
import com.tianji.common.domain.dto.PageDTO;
import com.tianji.common.exceptions.BadRequestException;
import com.tianji.common.exceptions.BizIllegalException;
import com.tianji.common.utils.*;
import com.tianji.promotion.constants.PromotionConstant;
import com.tianji.promotion.domain.dto.CouponFormDTO;
import com.tianji.promotion.domain.dto.CouponIssueFormDTO;
import com.tianji.promotion.domain.po.Coupon;
import com.tianji.promotion.domain.po.CouponScope;
import com.tianji.promotion.domain.po.UserCoupon;
import com.tianji.promotion.domain.query.CouponQuery;
import com.tianji.promotion.domain.vo.CouponDetailVO;
import com.tianji.promotion.domain.vo.CouponPageVO;
import com.tianji.promotion.domain.vo.CouponScopeVO;
import com.tianji.promotion.domain.vo.CouponVO;
import com.tianji.promotion.enums.CouponStatus;
import com.tianji.promotion.enums.ObtainType;
import com.tianji.promotion.enums.UserCouponStatus;
import com.tianji.promotion.mapper.CouponMapper;
import com.tianji.promotion.service.ICouponScopeService;
import com.tianji.promotion.service.ICouponService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.tianji.promotion.service.IExchangeCodeService;
import com.tianji.promotion.service.IUserCouponService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
@Slf4j
public class CouponServiceImpl extends ServiceImpl<CouponMapper, Coupon> implements ICouponService {

    private final ICouponScopeService couponScopeService;
    private final IExchangeCodeService exchangeCodeService;
    private final IUserCouponService userCouponService;

    private final CategoryClient categoryClient;

    private final StringRedisTemplate redisTemplate;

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

    @Override
    public PageDTO<CouponPageVO> queryCouponsByPage(CouponQuery query) {
        String name = query.getName();
        Integer status = query.getStatus();
        Integer type = query.getType();
        Page<Coupon> page = lambdaQuery()
                .eq(status != null, Coupon::getStatus, status)
                .eq(type != null, Coupon::getType, type)
                .like(StringUtils.isNotBlank(name), Coupon::getName, name)
                .page(query.toMpPageDefaultSortByCreateTimeDesc());
        List<Coupon> records = page.getRecords();
        if (CollUtils.isEmpty(records)) {
            return PageDTO.empty(page);
        }
        List<CouponPageVO> list = BeanUtils.copyList(records, CouponPageVO.class);
        return PageDTO.of(page, list);
    }

    @Override
    public CouponDetailVO queryCouponDetailById(Long id) {
        Coupon coupon = getById(id);
        CouponDetailVO vo = BeanUtils.copyProperties(coupon, CouponDetailVO.class);
        List<CouponScope> list = couponScopeService.lambdaQuery()
                .eq(CouponScope::getCouponId, id)
                .list();
        if (CollUtils.isEmpty(list)) {
            return vo;
        }
        List<CategoryBasicDTO> categoryList = categoryClient.getAllOfOneLevel();
        Map<Long, CategoryBasicDTO> categoryMap = categoryList.stream().collect(Collectors.toMap(CategoryBasicDTO::getId, dto -> dto));
        List<CouponScopeVO> scopes = new ArrayList<>(list.size());
        for (CouponScope couponScope : list) {
            scopes.add(new CouponScopeVO(couponScope.getId(), categoryMap.get(couponScope.getBizId()).getName()));
        }
        vo.setSpecific(true);
        vo.setScopes(scopes);
        return vo;
    }

    @Override
    public void updateCoupon(Long id, CouponFormDTO dto) {
        Coupon coupon = getById(id);
        if (coupon.getStatus() != CouponStatus.DRAFT) {
            throw new BizIllegalException("只有代发放的优惠券才能修改");
        }
        updateById(BeanUtils.copyProperties(dto, Coupon.class));
        // 删除原有优惠券作用范围
        couponScopeService.remove(new LambdaQueryWrapper<CouponScope>().eq(CouponScope::getCouponId, id));
        if (dto.getSpecific()) {
            List<CouponScope> list = dto.getScopes().stream().map(bizId ->
                    new CouponScope().setCouponId(id).setBizId(bizId))
                    .collect(Collectors.toList());
            couponScopeService.saveBatch(list);
        }
    }

    @Override
    public void deleteCoupon(Long id) {
        Coupon coupon = getById(id);
        if (coupon.getStatus() != CouponStatus.DRAFT) {
            throw new BizIllegalException("只有代发放的优惠券才能删除");
        }
        removeById(id);
        couponScopeService.remove(new LambdaQueryWrapper<CouponScope>().eq(CouponScope::getCouponId, id));
    }

    @Override
    @Transactional
    public void beginIssue(Long id, CouponIssueFormDTO dto) {
        Coupon coupon = getById(id);
        if (coupon == null) {
            throw new BadRequestException("优惠券不存在");
        }
        // 只有代发放和暂停状态的优惠券才能发放
        if (coupon.getStatus() != CouponStatus.DRAFT && coupon.getStatus() != CouponStatus.PAUSE) {
            throw new BizIllegalException("只有代发放的优惠券才能发放");
        }
        LocalDateTime issueBeginTime = dto.getIssueBeginTime();
        LocalDateTime now = LocalDateTime.now();
        boolean isBegin = issueBeginTime == null || !issueBeginTime.isAfter(now);
        Coupon c = BeanUtils.copyProperties(dto, Coupon.class);
        c.setId(id);
        if (isBegin) {
            c.setStatus(CouponStatus.ISSUING);
            c.setIssueBeginTime(now);
        } else {
            c.setStatus(CouponStatus.UN_ISSUE);
        }
        updateById(c);

        if (isBegin) {
            // 立即发放，添加缓存
            coupon.setIssueBeginTime(c.getIssueBeginTime());
            coupon.setIssueEndTime(c.getIssueEndTime());
            cacheCouponInfo(coupon);
        }

        // 若获取方式为兑换码，且优惠券状态为未发放，则生成兑换码
        if (coupon.getObtainWay() == ObtainType.ISSUE && coupon.getStatus() == CouponStatus.DRAFT) {
            coupon.setIssueEndTime(c.getIssueEndTime());
            log.info("before async call, couponId={}", coupon.getId());
            exchangeCodeService.generateExchangeCodes(coupon);
            log.info("after async call, couponId={}", coupon.getId());
        }
    }

    private void cacheCouponInfo(Coupon coupon) {
        Map<String, String> map = new HashMap<>(4);
        map.put("issueBeginTime", String.valueOf(DateUtils.toEpochMilli(coupon.getIssueBeginTime())));
        map.put("issueEndTime", String.valueOf(DateUtils.toEpochMilli(coupon.getIssueEndTime())));
        map.put("totalNum", String.valueOf(coupon.getTotalNum()));
        map.put("userLimit", String.valueOf(coupon.getUserLimit()));

        redisTemplate.opsForHash().putAll(PromotionConstant.COUPON_CACHE_KEY_PREFIX + coupon.getId(), map);
    }

    @Override
    public void pauseIssue(Long id) {
        Coupon coupon = getById(id);
        if (coupon.getStatus() != CouponStatus.ISSUING) {
            throw new BizIllegalException("只有发放中的优惠券才能暂停");
        }
        updateById(new Coupon().setId(id).setStatus(CouponStatus.PAUSE));

        // 移除缓存
        redisTemplate.delete(PromotionConstant.COUPON_CACHE_KEY_PREFIX + id);
    }

    @Override
    public List<CouponVO> queryIssuingCoupons() {
        // 1. 查询发放中的手动领取的优惠券列表
        List<Coupon> couponList = lambdaQuery()
                .eq(Coupon::getStatus, CouponStatus.ISSUING)
                .eq(Coupon::getObtainWay, ObtainType.PUBLIC)
                .list();
        if (CollUtils.isEmpty(couponList)) {
            return CollUtils.emptyList();
        }
        List<Long> couponIds = couponList.stream().map(Coupon::getId).collect(Collectors.toList());

        // 2. 统计当前用户已经领取和已领取未使用的优惠券数量
        List<UserCoupon> userCoupons = userCouponService.lambdaQuery()
                .eq(UserCoupon::getUserId, UserContext.getUser())
                .in(UserCoupon::getCouponId, couponIds)
                .list();
        // 2.1 统计已领取的优惠券数量
        Map<Long, Long> issuedCoupons = userCoupons.stream()
                .collect(Collectors.groupingBy(UserCoupon::getCouponId, Collectors.counting()));
        // 2.2 统计已领取未使用的优惠券数量
        Map<Long, Long> unusedCoupons = userCoupons.stream()
                .filter(c -> c.getStatus() == UserCouponStatus.UNUSED)
                .collect(Collectors.groupingBy(UserCoupon::getCouponId, Collectors.counting()));

        // 3. 封装VO
        List<CouponVO> list = new ArrayList<>(couponList.size());
        for (Coupon coupon : couponList) {
            CouponVO couponVO = BeanUtils.copyProperties(coupon, CouponVO.class);
            // 已领取数量小于总数量 && 已领取数量小于用户限领数量
            couponVO.setAvailable(
                    coupon.getIssueNum() < coupon.getTotalNum() &&
                    issuedCoupons.getOrDefault(coupon.getId(), 0L) < coupon.getUserLimit());
            // 可使用：已领取未使用的优惠券数量大于0
            couponVO.setReceived(unusedCoupons.getOrDefault(coupon.getId(), 0L) > 0);
            list.add(couponVO);
        }
        return list;
    }
}
