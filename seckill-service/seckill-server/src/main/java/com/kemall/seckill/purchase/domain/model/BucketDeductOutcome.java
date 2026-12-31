package com.kemall.seckill.purchase.domain.model;

/**
 * 库存桶扣减结论。
 *
 * @param status   结论
 * @param quantity 实际扣减数量（仅 SUCCESS / IDEMPOTENT 有意义）
 */
public record BucketDeductOutcome(BucketDeductStatus status, int quantity) {

    public static BucketDeductOutcome success(int quantity) {
        return new BucketDeductOutcome(BucketDeductStatus.SUCCESS, quantity);
    }

    public static BucketDeductOutcome idempotent(int quantity) {
        return new BucketDeductOutcome(BucketDeductStatus.IDEMPOTENT, quantity);
    }

    public static BucketDeductOutcome insufficient() {
        return new BucketDeductOutcome(BucketDeductStatus.INSUFFICIENT, 0);
    }

    public static BucketDeductOutcome abnormal() {
        return new BucketDeductOutcome(BucketDeductStatus.ABNORMAL, 0);
    }

    public static BucketDeductOutcome unknown() {
        return new BucketDeductOutcome(BucketDeductStatus.UNKNOWN, 0);
    }

    public boolean succeeded() {
        return status == BucketDeductStatus.SUCCESS || status == BucketDeductStatus.IDEMPOTENT;
    }
}
