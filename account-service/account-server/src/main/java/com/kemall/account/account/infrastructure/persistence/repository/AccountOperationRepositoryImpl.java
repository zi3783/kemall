package com.kemall.account.account.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.account.account.domain.model.AccountOperation;
import com.kemall.account.account.domain.model.OperationStatus;
import com.kemall.account.account.domain.model.TransactionType;
import com.kemall.account.account.domain.repository.AccountOperationRepository;
import com.kemall.account.account.infrastructure.persistence.entity.AccountOperationPO;
import com.kemall.account.account.infrastructure.persistence.mapper.AccountOperationMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * 资金命令幂等记录仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class AccountOperationRepositoryImpl implements AccountOperationRepository {

    private final AccountOperationMapper operationMapper;

    @Override
    public void save(AccountOperation operation) {
        AccountOperationPO po = toPO(operation);
        po.setId(operation.getId() == null ? IdWorker.getId() : operation.getId());
        operationMapper.insert(po);
        operation.setId(po.getId());
    }

    @Override
    public void update(AccountOperation operation) {
        operationMapper.updateById(toPO(operation));
    }

    @Override
    public Optional<AccountOperation> findById(long id) {
        return Optional.ofNullable(toDomain(operationMapper.selectById(id)));
    }

    @Override
    public Optional<AccountOperation> findByIdempotencyKey(long tenantId, long shopId, long accountId,
                                                           TransactionType operationType,
                                                           String idempotencyKey) {
        return Optional.ofNullable(toDomain(operationMapper.findByIdempotencyKey(tenantId, shopId,
                accountId, operationType.code(), idempotencyKey)));
    }

    @Override
    public Optional<AccountOperation> findLatestByKey(long tenantId, long shopId, long accountId,
                                                      String idempotencyKey) {
        return Optional.ofNullable(toDomain(operationMapper.findLatestByKey(tenantId, shopId,
                accountId, idempotencyKey)));
    }

    @Override
    public boolean tryTakeover(long id, LocalDateTime staleBefore, LocalDateTime now) {
        return operationMapper.tryTakeover(id, staleBefore, now) > 0;
    }

    @Override
    public boolean tryResumeFailed(long id, LocalDateTime now) {
        return operationMapper.tryResumeFailed(id, now) > 0;
    }

    @Override
    public void markSuccess(long id, Long transactionId, String resultCode, String resultMessage,
                            String resultPayload, LocalDateTime completedAt) {
        operationMapper.markSuccess(id, transactionId, resultCode, resultMessage, resultPayload,
                completedAt);
    }

    @Override
    public boolean markFailedIfProcessing(long id, String resultCode, String resultMessage,
                                          LocalDateTime completedAt) {
        return operationMapper.markFailedIfProcessing(id, resultCode, resultMessage, completedAt) > 0;
    }

    // ------------------------------------------------------------------
    // 映射
    // ------------------------------------------------------------------

    private AccountOperationPO toPO(AccountOperation operation) {
        AccountOperationPO po = new AccountOperationPO();
        po.setId(operation.getId());
        po.setTenantId(operation.getTenantId());
        po.setShopId(operation.getShopId());
        po.setAccountId(operation.getAccountId());
        po.setOperationType(operation.getOperationType() == null
                ? null : operation.getOperationType().code());
        po.setIdempotencyKey(operation.getIdempotencyKey());
        po.setRequestHash(operation.getRequestHash());
        po.setStatus(operation.getStatus() == null ? null : operation.getStatus().code());
        po.setTransactionId(operation.getTransactionId());
        po.setResultCode(operation.getResultCode());
        po.setResultMessage(operation.getResultMessage());
        po.setResultPayload(operation.getResultPayload());
        po.setCreatedAt(operation.getCreatedAt());
        po.setCompletedAt(operation.getCompletedAt());
        return po;
    }

    private AccountOperation toDomain(AccountOperationPO po) {
        if (po == null) {
            return null;
        }
        return AccountOperation.builder()
                .id(po.getId())
                .tenantId(nz(po.getTenantId()))
                .shopId(nz(po.getShopId()))
                .accountId(nz(po.getAccountId()))
                .operationType(TransactionType.fromCode(po.getOperationType()))
                .idempotencyKey(po.getIdempotencyKey())
                .requestHash(po.getRequestHash())
                .status(OperationStatus.fromCode(po.getStatus()))
                .transactionId(po.getTransactionId())
                .resultCode(po.getResultCode())
                .resultMessage(po.getResultMessage())
                .resultPayload(po.getResultPayload())
                .createdAt(po.getCreatedAt())
                .completedAt(po.getCompletedAt())
                .build();
    }

    private static long nz(Long value) {
        return value == null ? 0L : value;
    }
}
