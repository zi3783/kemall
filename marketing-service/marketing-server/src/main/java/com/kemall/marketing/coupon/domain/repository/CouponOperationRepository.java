package com.kemall.marketing.coupon.domain.repository;

import com.kemall.marketing.coupon.domain.model.CouponOperation;
import com.kemall.marketing.coupon.domain.model.CouponOperationType;

import java.util.Optional;

/**
 * 优惠券操作幂等记录仓储接口。
 */
public interface CouponOperationRepository {

    void save(CouponOperation operation);

    /** 按（租户, 操作类型, 幂等键）查询，唯一键 uk_coupon_operation_idempotency。 */
    Optional<CouponOperation> findByIdempotencyKey(long tenantId, CouponOperationType operationType,
                                                   String idempotencyKey);
}
