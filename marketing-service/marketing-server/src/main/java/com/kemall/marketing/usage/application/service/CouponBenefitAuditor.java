package com.kemall.marketing.usage.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.marketing.common.util.Hashing;
import com.kemall.marketing.coupon.domain.model.CouponLogActionType;
import com.kemall.marketing.coupon.domain.model.CouponOperation;
import com.kemall.marketing.coupon.domain.model.CouponOperationType;
import com.kemall.marketing.coupon.domain.model.CouponUseLog;
import com.kemall.marketing.coupon.domain.model.OperatorType;
import com.kemall.marketing.coupon.domain.model.UserCouponStatus;
import com.kemall.marketing.coupon.domain.repository.CouponOperationRepository;
import com.kemall.marketing.coupon.domain.repository.CouponUseLogRepository;
import com.kemall.marketing.outbox.application.service.MarketingOutboxWriter;
import com.kemall.marketing.outbox.domain.model.MarketingEventTypes;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 优惠券权益操作审计组件：同一本地事务内写操作记录、审计日志与领域事件。
 *
 * <p>幂等键格式 {@code bizId:couponId}，重复调用直接跳过，避免二次写入。</p>
 */
@Component
@RequiredArgsConstructor
public class CouponBenefitAuditor {

    private final CouponOperationRepository operationRepository;
    private final CouponUseLogRepository useLogRepository;
    private final MarketingOutboxWriter outboxWriter;

    /**
     * @param bizRef 业务引用（订单组号 / 子订单号）
     * @param bizId  幂等前缀（TCC 场景传 XID，事件场景传业务单号）
     */
    public void record(long tenantId, long couponId, String bizRef, String bizId, LocalDateTime now,
                       CouponOperationType operationType, CouponLogActionType actionType,
                       UserCouponStatus beforeStatus, UserCouponStatus afterStatus,
                       String eventType, String remark) {
        String idempotencyKey = bizId + ":" + couponId;
        if (operationRepository.findByIdempotencyKey(tenantId, operationType, idempotencyKey).isPresent()) {
            return;
        }
        long operationId = IdWorker.getId();
        operationRepository.save(CouponOperation.succeeded(operationId, tenantId, couponId, operationType,
                idempotencyKey, Hashing.sha256Hex(idempotencyKey), OperatorType.SYSTEM, null, now));

        useLogRepository.save(CouponUseLog.builder()
                .tenantId(tenantId)
                .couponId(couponId)
                .operationId(operationId)
                .orderNo(bizRef)
                .actionType(actionType)
                .beforeStatus(beforeStatus)
                .afterStatus(afterStatus)
                .operatorType(OperatorType.SYSTEM)
                .remark(remark)
                .build());

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("couponId", couponId);
        payload.put("orderRef", bizRef);
        payload.put("action", actionType.name());
        payload.put("occurredAt", now);
        outboxWriter.write(eventType, eventType + ":" + bizRef + ":" + couponId,
                tenantId, 0L, MarketingEventTypes.AGGREGATE_USER_COUPON, couponId, payload);
    }
}
