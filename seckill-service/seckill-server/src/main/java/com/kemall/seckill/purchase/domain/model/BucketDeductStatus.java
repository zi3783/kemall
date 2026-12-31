package com.kemall.seckill.purchase.domain.model;

/**
 * 单个库存桶的扣减结论（业务语义，不含 Redis 细节）。
 */
public enum BucketDeductStatus {

    /** 本次扣减成功 */
    SUCCESS,

    /** 幂等命中：该请求在此桶已扣减成功 */
    IDEMPOTENT,

    /** 桶库存不足：唯一允许换下一个桶的结论 */
    INSUFFICIENT,

    /** 库存账异常（存储结构被破坏），不可自动重试 */
    ABNORMAL,

    /** 结果未知：多次核实后仍无法确认是否扣减 */
    UNKNOWN,
    ;
}
