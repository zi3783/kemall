package com.kemall.marketing.coupon.domain.model;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 优惠券操作幂等记录（coupon_operation）。
 *
 * <p>同一租户 + 操作类型 + 幂等键唯一标识一次逻辑请求。</p>
 */
@Data
@Builder
public class CouponOperation {

    private Long id;

    private Long tenantId;

    private Long couponId;

    private CouponOperationType operationType;

    private String idempotencyKey;

    /** 请求内容 SHA-256（64 位十六进制） */
    private String requestHash;

    private String orderNo;

    private OperatorType operatorType;

    private Long operatorId;

    private CouponOperationStatus status;

    private String resultJson;

    private String errorCode;

    private String errorMessage;

    private LocalDateTime processingStartedAt;

    private LocalDateTime completedAt;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    /**
     * 构造一条已成功的操作记录。
     */
    public static CouponOperation succeeded(long id, long tenantId, long couponId,
                                           CouponOperationType operationType, String idempotencyKey,
                                           String requestHash, OperatorType operatorType, Long operatorId,
                                           LocalDateTime now) {
        return CouponOperation.builder()
                .id(id)
                .tenantId(tenantId)
                .couponId(couponId)
                .operationType(operationType)
                .idempotencyKey(idempotencyKey)
                .requestHash(requestHash)
                .operatorType(operatorType)
                .operatorId(operatorId)
                .status(CouponOperationStatus.SUCCESS)
                .processingStartedAt(now)
                .completedAt(now)
                .build();
    }
}
