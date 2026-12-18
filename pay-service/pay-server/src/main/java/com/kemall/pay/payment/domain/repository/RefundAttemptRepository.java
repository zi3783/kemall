package com.kemall.pay.payment.domain.repository;

import com.kemall.pay.payment.domain.model.RefundAttempt;

import java.util.Optional;

/**
 * 退款执行尝试仓储端口。
 */
public interface RefundAttemptRepository {

    void save(RefundAttempt attempt);

    void update(RefundAttempt attempt);

    Optional<RefundAttempt> find(long refundId, int attemptNo);

    Optional<RefundAttempt> findByIdForUpdate(long attemptId);

    Optional<Integer> findMaxAttemptNo(long refundId);

    /**
     * 退款单下「待执行/处理中」的尝试（FOR UPDATE，确保同一退款单同时只有一个进行中的执行）。
     */
    Optional<RefundAttempt> findPendingOrProcessingForUpdate(long refundId);
}
