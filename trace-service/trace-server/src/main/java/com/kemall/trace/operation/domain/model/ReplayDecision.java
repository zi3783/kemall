package com.kemall.trace.operation.domain.model;

/**
 * 幂等重放判定结果（订单操作幂等规则的输出）。
 *
 * <p>对应 DDL 实现约束 5：RPC 结果未知必须以同一幂等身份查询/重放，
 * 禁止新建退款/释放/扣减/入库。判定由
 * {@code OperationIdempotencyDomainService.decideReplay} 输出，
 * 应用层据此决定执行、返回既有结果或抛出既有拒绝。</p>
 */
public enum ReplayDecision {

    /** 首次执行：无同键记录，创建操作记录并执行 */
    EXECUTE_NEW,

    /** 重试执行：同键记录处于处理中/可重试失败，以同一身份继续执行 */
    RETRY_EXECUTION,

    /** 返回既有成功结果：同键记录已成功，禁止重复执行副作用 */
    RETURN_SUCCESS_RESULT,

    /** 抛出既有业务拒绝：同键记录曾被业务拒绝，原样拒绝本次请求 */
    THROW_RECORDED_REJECTION,

    /** 提示人工处理：同键记录处于需人工处理态 */
    THROW_MANUAL_REQUIRED,
    ;
}
