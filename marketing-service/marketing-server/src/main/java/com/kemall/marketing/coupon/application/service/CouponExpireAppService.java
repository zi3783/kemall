package com.kemall.marketing.coupon.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.marketing.common.util.Hashing;
import com.kemall.marketing.coupon.domain.model.CouponLogActionType;
import com.kemall.marketing.coupon.domain.model.CouponOperation;
import com.kemall.marketing.coupon.domain.model.CouponOperationType;
import com.kemall.marketing.coupon.domain.model.CouponUseLog;
import com.kemall.marketing.coupon.domain.model.OperatorType;
import com.kemall.marketing.coupon.domain.model.UserCoupon;
import com.kemall.marketing.coupon.domain.model.UserCouponStatus;
import com.kemall.marketing.coupon.domain.repository.CouponOperationRepository;
import com.kemall.marketing.coupon.domain.repository.CouponUseLogRepository;
import com.kemall.marketing.coupon.domain.repository.UserCouponRepository;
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
 * 用户优惠券过期处理服务。
 *
 * <p>由定时任务按条调用，每条独立事务；幂等键固定为 EXPIRE:{couponId}，
 * 重复执行不会产生重复操作记录。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CouponExpireAppService {

    private final UserCouponRepository userCouponRepository;
    private final CouponOperationRepository operationRepository;
    private final CouponUseLogRepository useLogRepository;
    private final MarketingOutboxWriter outboxWriter;

    /**
     * 处理单张过期券。
     *
     * @return true 表示本次完成过期迁移；false 表示无需处理（不存在 / 终态 / 未过期 / 并发已处理）
     */
    @Transactional(rollbackFor = Exception.class)
    public boolean expireOne(long tenantId, long couponId) {
        UserCoupon coupon = userCouponRepository.findByIdForUpdate(tenantId, couponId).orElse(null);
        if (coupon == null || coupon.isTerminal()) {
            return false;
        }
        LocalDateTime now = LocalDateTime.now();
        if (!coupon.isExpiredAt(now)) {
            return false;
        }

        UserCouponStatus beforeStatus = coupon.getStatus();
        int affected = userCouponRepository.expire(tenantId, couponId);
        if (affected == 0) {
            return false;
        }

        long operationId = IdWorker.getId();
        String idempotencyKey = "EXPIRE:" + couponId;
        operationRepository.save(CouponOperation.succeeded(operationId, tenantId, couponId,
                CouponOperationType.REVOKE, idempotencyKey, Hashing.sha256Hex(idempotencyKey),
                OperatorType.SYSTEM, null, now));

        useLogRepository.save(CouponUseLog.builder()
                .tenantId(tenantId)
                .couponId(couponId)
                .operationId(operationId)
                .actionType(CouponLogActionType.EXPIRE)
                .beforeStatus(beforeStatus)
                .afterStatus(UserCouponStatus.EXPIRED)
                .operatorType(OperatorType.SYSTEM)
                .remark("优惠券有效期到期，系统自动过期")
                .build());

        writeExpiredEvent(coupon, tenantId);
        return true;
    }

    private void writeExpiredEvent(UserCoupon coupon, long tenantId) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("couponId", coupon.getId());
        payload.put("couponCode", coupon.getCouponCode());
        payload.put("templateId", coupon.getTemplateId());
        payload.put("userId", coupon.getUserId());
        payload.put("shopId", coupon.getShopId());
        payload.put("validEndAt", coupon.getValidEndAt());
        outboxWriter.write(MarketingEventTypes.COUPON_EXPIRED,
                MarketingEventTypes.COUPON_EXPIRED + ":" + coupon.getCouponCode(),
                tenantId, coupon.getShopId(), MarketingEventTypes.AGGREGATE_USER_COUPON,
                coupon.getId(), payload);
    }
}
