package com.kemall.inventory.stock.operation.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.inventory.stock.operation.domain.exception.OperationBusinessException;
import com.kemall.inventory.stock.operation.domain.exception.OperationErrorCode;
import com.kemall.inventory.stock.operation.domain.model.OperationType;
import com.kemall.inventory.stock.operation.domain.model.StockOperation;
import com.kemall.inventory.stock.operation.domain.repository.OperationRepository;
import com.kemall.inventory.stock.operation.infrastructure.persistence.entity.StockOperationPO;
import com.kemall.inventory.stock.operation.infrastructure.persistence.mapper.StockOperationMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * 库存操作仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class StockOperationRepositoryImpl implements OperationRepository {

    private final StockOperationMapper stockOperationMapper;

    @Override
    public Optional<StockOperation> findByIdempotencyKey(long tenantId, long shopId, String idempotencyKey) {
        return Optional.ofNullable(stockOperationMapper.selectByIdempotencyKey(tenantId, shopId, idempotencyKey))
                .map(this::toDomain);
    }

    @Override
    public Optional<StockOperation> findByOperationNo(long tenantId, String operationNo) {
        return Optional.ofNullable(stockOperationMapper.selectByOperationNo(tenantId, operationNo))
                .map(this::toDomain);
    }

    @Override
    public StockOperation save(StockOperation operation) {
        StockOperationPO po = toPO(operation);
        if (po.getId() == null) {
            po.setId(IdWorker.getId());
        }
        if (po.getStatus() == null) {
            po.setStatus(StockOperation.STATUS_SUCCESS);
        }
        if (po.getCompletedAt() == null) {
            po.setCompletedAt(LocalDateTime.now());
        }
        stockOperationMapper.insert(po);
        operation.setId(po.getId());
        operation.setCreatedAt(po.getCreatedAt());
        operation.setCompletedAt(po.getCompletedAt());
        return operation;
    }

    @Override
    public void acquireIdempotencyLock(long tenantId, long shopId, String idempotencyKey, int timeoutSeconds) {
        String key = buildLockKey(tenantId, shopId, idempotencyKey);
        Integer result = stockOperationMapper.getLock(key, timeoutSeconds);
        if (result == null || result != 1) {
            throw new OperationBusinessException(OperationErrorCode.OPERATION_LOCK_TIMEOUT);
        }
    }

    @Override
    public void releaseIdempotencyLock(long tenantId, long shopId, String idempotencyKey) {
        String key = buildLockKey(tenantId, shopId, idempotencyKey);
        stockOperationMapper.releaseLock(key);
    }

    private String buildLockKey(long tenantId, long shopId, String idempotencyKey) {
        return "inv:op:idem:" + tenantId + ":" + shopId + ":" + idempotencyKey;
    }

    private StockOperationPO toPO(StockOperation op) {
        StockOperationPO po = new StockOperationPO();
        po.setId(op.getId());
        po.setTenantId(op.getTenantId());
        po.setShopId(op.getShopId());
        po.setOperationNo(op.getOperationNo());
        po.setIdempotencyKey(op.getIdempotencyKey());
        po.setOperationType(op.getOperationType() == null ? null : op.getOperationType().name());
        po.setBizType(op.getBizType());
        po.setBizNo(op.getBizNo());
        po.setRequestHash(op.getRequestHash());
        po.setStatus(op.getStatus());
        po.setResultJson(op.getResultJson());
        po.setCompletedAt(op.getCompletedAt());
        return po;
    }

    private StockOperation toDomain(StockOperationPO po) {
        return StockOperation.builder()
                .id(po.getId())
                .tenantId(po.getTenantId())
                .shopId(po.getShopId())
                .operationNo(po.getOperationNo())
                .idempotencyKey(po.getIdempotencyKey())
                .operationType(po.getOperationType() == null ? null : OperationType.fromCode(po.getOperationType()))
                .bizType(po.getBizType())
                .bizNo(po.getBizNo())
                .requestHash(po.getRequestHash())
                .status(po.getStatus())
                .resultJson(po.getResultJson())
                .createdAt(po.getCreatedAt())
                .completedAt(po.getCompletedAt())
                .build();
    }
}
