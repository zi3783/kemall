package com.kemall.pay.payment.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.kemall.pay.payment.domain.model.PaymentAttempt;
import com.kemall.pay.payment.domain.repository.PaymentAttemptRepository;
import com.kemall.pay.payment.infrastructure.persistence.entity.PaymentAttemptPO;
import com.kemall.pay.payment.infrastructure.persistence.mapper.PaymentAttemptMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * 支付执行尝试仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class PaymentAttemptRepositoryImpl implements PaymentAttemptRepository {

    private final PaymentAttemptMapper attemptMapper;

    @Override
    public void save(PaymentAttempt attempt) {
        attemptMapper.insert(toPO(attempt));
    }

    @Override
    public void update(PaymentAttempt attempt) {
        attemptMapper.updateById(toPO(attempt));
    }

    @Override
    public Optional<PaymentAttempt> find(long tenantId, long paymentId, int attemptNo) {
        return Optional.ofNullable(attemptMapper.selectByAttemptNo(tenantId, paymentId, attemptNo))
                .map(this::toDomain);
    }

    @Override
    public Optional<Integer> findMaxAttemptNo(long paymentId) {
        return Optional.ofNullable(attemptMapper.selectMaxAttemptNo(paymentId));
    }

    @Override
    public Optional<PaymentAttempt> findPendingOrProcessingForUpdate(long paymentId) {
        return Optional.ofNullable(attemptMapper.selectPendingOrProcessingForUpdate(paymentId))
                .map(this::toDomain);
    }

    @Override
    public Optional<PaymentAttempt> findLatestForUpdate(long paymentId) {
        return Optional.ofNullable(attemptMapper.selectLatestForUpdate(paymentId))
                .map(this::toDomain);
    }

    @Override
    public Optional<PaymentAttempt> findSuccessByPaymentId(long paymentId) {
        return Optional.ofNullable(attemptMapper.selectSuccessByPaymentId(paymentId))
                .map(this::toDomain);
    }

    @Override
    public Optional<PaymentAttempt> findByIdForUpdate(long attemptId) {
        return Optional.ofNullable(attemptMapper.selectByIdForUpdate(attemptId))
                .map(this::toDomain);
    }

    private PaymentAttemptPO toPO(PaymentAttempt attempt) {
        PaymentAttemptPO po = new PaymentAttemptPO();
        po.setId(attempt.getId());
        po.setTenantId(attempt.getTenantId());
        po.setPaymentId(attempt.getPaymentId());
        po.setPaymentNo(attempt.getPaymentNo());
        po.setAttemptNo(attempt.getAttemptNo());
        po.setProviderType(attempt.getProviderType());
        po.setProviderAccountRef(attempt.getProviderAccountRef());
        po.setRequestNo(attempt.getRequestNo());
        po.setProviderTransactionNo(attempt.getProviderTransactionNo());
        po.setAmount(attempt.getAmount());
        po.setStatus(attempt.getStatus() == null ? null : attempt.getStatus().code());
        po.setRequestAt(attempt.getRequestAt());
        po.setFinishedAt(attempt.getFinishedAt());
        po.setErrorCode(attempt.getErrorCode());
        po.setErrorMessage(attempt.getErrorMessage());
        po.setRequestSnapshot(attempt.getRequestSnapshot());
        po.setResponseSnapshot(attempt.getResponseSnapshot());
        return po;
    }

    private PaymentAttempt toDomain(PaymentAttemptPO po) {
        PaymentAttempt attempt = PaymentAttempt.restore(po.getId(), po.getTenantId(), po.getPaymentId(),
                po.getPaymentNo(), po.getAttemptNo(), po.getProviderType(), po.getProviderAccountRef(),
                po.getRequestNo(), po.getProviderTransactionNo(), po.getAmount(), po.getStatus(),
                po.getRequestAt(), po.getFinishedAt(), po.getErrorCode(), po.getErrorMessage(),
                po.getRequestSnapshot(), po.getResponseSnapshot());
        attempt.setCreatedAt(po.getCreatedAt());
        attempt.setUpdatedAt(po.getUpdatedAt());
        return attempt;
    }
}
