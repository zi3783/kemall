package com.kemall.marketing.coupon.application.service;

import com.kemall.common.contract.consumer.ConsumerSpaceContext;
import com.kemall.common.contract.result.PageResult;
import com.kemall.common.security.context.UserContext;
import com.kemall.marketing.common.exception.MarketingBusinessException;
import com.kemall.marketing.common.exception.MarketingErrorCode;
import com.kemall.marketing.coupon.application.dto.AvailableCouponResp;
import com.kemall.marketing.coupon.application.dto.UserCouponDetailResp;
import com.kemall.marketing.coupon.application.dto.UserCouponResp;
import com.kemall.marketing.coupon.domain.model.CouponTemplate;
import com.kemall.marketing.coupon.domain.model.UserCoupon;
import com.kemall.marketing.coupon.domain.model.UserCouponStatus;
import com.kemall.marketing.coupon.domain.repository.CouponTemplateRepository;
import com.kemall.marketing.coupon.domain.repository.UserCouponRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 优惠券查询应用服务（C 端）。
 *
 * <p>可领取列表限定当前租户 + 当前店铺；我的优惠券按租户 + 用户查询（跨店铺可见）。</p>
 */
@Service
@RequiredArgsConstructor
public class CouponQueryAppService {

    private final CouponTemplateRepository templateRepository;
    private final UserCouponRepository userCouponRepository;
    private final CouponRespAssembler assembler;

    /**
     * 当前店铺可领取优惠券列表（批量补齐当前用户已领数量，避免 N+1）。
     */
    public PageResult<AvailableCouponResp> pageAvailable(int page, int size) {
        ConsumerSpaceContext space = UserContext.requiredConsumerSpace();
        long tenantId = space.getTenantId();
        long shopId = space.getShopId() == null ? 0L : space.getShopId();
        long userId = UserContext.required().getUserId();

        PageResult<CouponTemplate> pageResult = templateRepository.pageAvailable(
                tenantId, shopId, LocalDateTime.now(), page, size);

        List<Long> templateIds = pageResult.getRecords().stream().map(CouponTemplate::getId).toList();
        Map<Long, Integer> receivedCounts = userCouponRepository.countByUserAndTemplates(tenantId, userId, templateIds);

        List<AvailableCouponResp> records = pageResult.getRecords().stream()
                .map(t -> assembler.toAvailableResp(t, receivedCounts.getOrDefault(t.getId(), 0)))
                .toList();
        return PageResult.of(records, pageResult.getTotal(), pageResult.getPage(), pageResult.getSize());
    }

    /**
     * 我的优惠券列表（一次分页 + 一次批量加载模板）。
     */
    public PageResult<UserCouponResp> pageMyCoupons(Integer status, int page, int size) {
        ConsumerSpaceContext space = UserContext.requiredConsumerSpace();
        long tenantId = space.getTenantId();
        long userId = UserContext.required().getUserId();
        UserCouponStatus statusEnum = status == null ? null : UserCouponStatus.fromCode(status);

        PageResult<UserCoupon> pageResult = userCouponRepository.pageByUser(tenantId, userId, statusEnum, page, size);

        List<Long> templateIds = pageResult.getRecords().stream()
                .map(UserCoupon::getTemplateId).distinct().toList();
        Map<Long, CouponTemplate> templates = templateRepository.findByIds(tenantId, templateIds);

        List<UserCouponResp> records = pageResult.getRecords().stream()
                .map(c -> assembler.toUserCouponResp(c, templates.get(c.getTemplateId())))
                .toList();
        return PageResult.of(records, pageResult.getTotal(), pageResult.getPage(), pageResult.getSize());
    }

    /**
     * 我的优惠券详情（强校验归属，越权按不存在处理）。
     */
    public UserCouponDetailResp detail(String couponCode) {
        ConsumerSpaceContext space = UserContext.requiredConsumerSpace();
        long tenantId = space.getTenantId();
        long userId = UserContext.required().getUserId();

        UserCoupon coupon = userCouponRepository.findByCouponCode(tenantId, userId, couponCode)
                .orElseThrow(() -> new MarketingBusinessException(MarketingErrorCode.USER_COUPON_NOT_FOUND,
                        Map.of("couponCode", couponCode)));

        CouponTemplate template = templateRepository.findById(tenantId, coupon.getTemplateId()).orElse(null);
        return assembler.toUserCouponDetailResp(coupon, template);
    }
}
