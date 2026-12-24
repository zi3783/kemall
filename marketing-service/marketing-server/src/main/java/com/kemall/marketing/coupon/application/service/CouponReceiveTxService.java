package com.kemall.marketing.coupon.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.marketing.common.exception.MarketingBusinessException;
import com.kemall.marketing.common.exception.MarketingErrorCode;
import com.kemall.marketing.coupon.domain.model.CouponTemplate;
import com.kemall.marketing.coupon.domain.model.UserCoupon;
import com.kemall.marketing.coupon.domain.repository.CouponTemplateRepository;
import com.kemall.marketing.coupon.domain.repository.UserCouponRepository;
import com.kemall.marketing.coupon.domain.service.CouponReceiveDomainService;
import com.kemall.marketing.outbox.application.service.MarketingOutboxWriter;
import com.kemall.marketing.outbox.domain.model.MarketingEventTypes;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 领取优惠券事务服务（独立 Bean，确保锁在事务提交后才释放）。
 *
 * <p>事务内顺序：资格校验 → 限领校验 → 原子扣库存 → 落库 → 写 Outbox。
 * 唯一键 uk_coupon_receive_request 与 coupon_code 兜底并发重复。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CouponReceiveTxService {

    private final CouponTemplateRepository templateRepository;
    private final UserCouponRepository userCouponRepository;
    private final CouponReceiveDomainService domainService;
    private final MarketingOutboxWriter outboxWriter;

    /**
     * 在本地事务内完成一次领取。
     */
    @Transactional(rollbackFor = Exception.class)
    public UserCoupon receive(long tenantId, long shopId, long userId,
                              String templateNo, String receiveRequestId) {
        LocalDateTime now = LocalDateTime.now();

        CouponTemplate template = templateRepository.findByTemplateNo(tenantId, shopId, templateNo)
                .orElseThrow(() -> new MarketingBusinessException(MarketingErrorCode.COUPON_TEMPLATE_NOT_FOUND,
                        Map.of("templateNo", templateNo)));
        domainService.assertReceivable(template, now);

        // 每人限领校验
        int received = userCouponRepository.countByUserAndTemplate(tenantId, userId, template.getId());
        if (received >= template.getPerUserLimit()) {
            throw new MarketingBusinessException(MarketingErrorCode.USER_COUPON_LIMIT_EXCEEDED,
                    Map.of("templateNo", templateNo,
                            "userId", userId,
                            "perUserLimit", template.getPerUserLimit(),
                            "receivedCount", received));
        }

        // 原子扣减库存
        int affected = templateRepository.increaseIssuedCount(tenantId, shopId, template.getId(), now);
        if (affected == 0) {
            // 回查定位精确失败原因（并发下状态/余量可能已变化）
            CouponTemplate latest = templateRepository.findByTemplateNo(tenantId, shopId, templateNo).orElse(null);
            domainService.assertReceivable(latest, now);
            throw new MarketingBusinessException(MarketingErrorCode.COUPON_TEMPLATE_OUT_OF_STOCK,
                    Map.of("templateNo", templateNo));
        }

        CouponReceiveDomainService.Validity validity = domainService.resolveValidity(template, now);
        long couponId = IdWorker.getId();
        String couponCode = "UC" + couponId;

        UserCoupon coupon = UserCoupon.received(couponId, tenantId, template.getShopId(), template.getId(),
                userId, couponCode, receiveRequestId, now, validity.validStartAt(), validity.validEndAt());
        userCouponRepository.save(coupon);

        writeReceivedEvent(coupon, tenantId);
        return coupon;
    }

    private void writeReceivedEvent(UserCoupon coupon, long tenantId) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("couponId", coupon.getId());
        payload.put("couponCode", coupon.getCouponCode());
        payload.put("templateId", coupon.getTemplateId());
        payload.put("userId", coupon.getUserId());
        payload.put("shopId", coupon.getShopId());
        payload.put("receivedAt", coupon.getReceivedAt());
        payload.put("validStartAt", coupon.getValidStartAt());
        payload.put("validEndAt", coupon.getValidEndAt());
        outboxWriter.write(MarketingEventTypes.COUPON_RECEIVED,
                MarketingEventTypes.COUPON_RECEIVED + ":" + coupon.getCouponCode(),
                tenantId, coupon.getShopId(), MarketingEventTypes.AGGREGATE_USER_COUPON,
                coupon.getId(), payload);
    }
}
