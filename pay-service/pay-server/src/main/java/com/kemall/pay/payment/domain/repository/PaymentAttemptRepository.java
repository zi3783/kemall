package com.kemall.pay.payment.domain.repository;

import com.kemall.pay.payment.domain.model.PaymentAttempt;

import java.util.Optional;

/**
 * 支付执行尝试仓储端口。
 */
public interface PaymentAttemptRepository {

    void save(PaymentAttempt attempt);

    /**
     * 更新（执行后持久化状态转移）。
     */
    void update(PaymentAttempt attempt);

    /**
     * 按支付单 + 执行序号查询（uk_payment_attempt_no）。
     */
    Optional<PaymentAttempt> find(long tenantId, long paymentId, int attemptNo);

    /**
     * 按支付单查最大执行序号（重新支付时新建 max+1）。
     */
    Optional<Integer> findMaxAttemptNo(long paymentId);

    /**
     * 查找支付单下「待执行/处理中」的 attempt（FOR UPDATE，重新支付时确保唯一性）。
     *
     * <p>返回空说明无进行中的 attempt，可以新建；非空说明已有未完成 attempt，
     * 重新支付调用方应等待或消费该 attempt 的结果。</p>
     */
    Optional<PaymentAttempt> findPendingOrProcessingForUpdate(long paymentId);

    /**
     * 按 attempt_id 锁定读（FOR UPDATE，执行路径串行化）。
     */
    Optional<PaymentAttempt> findByIdForUpdate(long attemptId);
}
