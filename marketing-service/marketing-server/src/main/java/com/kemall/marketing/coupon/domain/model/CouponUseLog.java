package com.kemall.marketing.coupon.domain.model;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 优惠券操作审计日志（coupon_use_log，append-only）。
 *
 * <p>一次操作至多生成一条汇总日志，唯一键 (tenant_id, operation_id) 兜底。</p>
 */
@Data
@Builder
public class CouponUseLog {

    private Long id;

    private Long tenantId;

    private Long couponId;

    /** 对应 coupon_operation.id */
    private Long operationId;

    private String orderNo;

    private CouponLogActionType actionType;

    private UserCouponStatus beforeStatus;

    private UserCouponStatus afterStatus;

    private OperatorType operatorType;

    private Long operatorId;

    private String remark;

    private LocalDateTime createdAt;
}
