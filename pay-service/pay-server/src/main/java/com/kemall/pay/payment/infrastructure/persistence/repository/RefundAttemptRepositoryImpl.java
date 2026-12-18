package com.kemall.pay.payment.infrastructure.persistence.repository;

import com.kemall.pay.payment.domain.model.RefundAttempt;
import com.kemall.pay.payment.domain.repository.RefundAttemptRepository;
import com.kemall.pay.payment.infrastructure.persistence.entity.RefundAttemptPO;
import com.kemall.pay.payment.infrastructure.persistence.mapper.RefundAttemptMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * 退款执行尝试仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class RefundAttemptRepositoryImpl implements RefundAttemptRepository {

    private final RefundAttemptMapper attemptMapper;

    @Override
    public void save(RefundAttempt attempt) {
        attemptMapper.insert(toPO(attempt));
    }

    @Override
    public void update(RefundAttempt attempt) {
        attemptMapper.updateById(toPO(attempt));
    }

    @Override
    public Optional<RefundAttempt> find(long refundId, int attemptNo) {
        return Optional.ofNullable(attemptMapper.selectByAttemptNo(refundId, attemptNo)).map(this::toDomain);
    }

    @Override
    public Optional<RefundAttempt> findByIdForUpdate(long attemptId) {
        return Optional.ofNullable(attemptMapper.selectByIdForUpdate(attemptId)).map(this::toDomain);
    }

    @Override
    public Optional<Integer> findMaxAttemptNo(long refundId) {
        return Optional.ofNullable(attemptMapper.selectMaxAttemptNo(refundId));
    }

    @Override
    public Optional<RefundAttempt> findPendingOrProcessingForUpdate(long refundId) {
        return Optional.ofNullable(attemptMapper.selectPendingOrProcessingForUpdate(refundId))
                .map(this::toDomain);
    }

    private RefundAttemptPO toPO(RefundAttempt attempt) {
        RefundAttemptPO po = new RefundAttemptPO();
        po.setId(attempt.getId());
        po.setTenantId(attempt.getTenantId());
        po.setRefundId(attempt.getRefundId());
        po.setRefundNo(attempt.getRefundNo());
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

    private RefundAttempt toDomain(RefundAttemptPO po) {
        RefundAttempt attempt = RefundAttempt.restore(po.getId(), po.getTenantId(), po.getRefundId(),
                po.getRefundNo(), po.getAttemptNo(), po.getProviderType(), po.getProviderAccountRef(),
                po.getRequestNo(), po.getProviderTransactionNo(), po.getAmount(), po.getStatus(),
                po.getRequestAt(), po.getFinishedAt(), po.getErrorCode(), po.getErrorMessage(),
                po.getRequestSnapshot(), po.getResponseSnapshot());
        attempt.setCreatedAt(po.getCreatedAt());
        attempt.setUpdatedAt(po.getUpdatedAt());
        return attempt;
    }
}
