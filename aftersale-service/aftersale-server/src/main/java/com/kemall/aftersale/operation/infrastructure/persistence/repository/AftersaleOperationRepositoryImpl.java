package com.kemall.aftersale.operation.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.kemall.aftersale.operation.domain.model.AftersaleOperation;
import com.kemall.aftersale.operation.domain.model.OperatorType;
import com.kemall.aftersale.operation.domain.repository.AftersaleOperationRepository;
import com.kemall.aftersale.operation.infrastructure.persistence.entity.AftersaleOperationPO;
import com.kemall.aftersale.operation.infrastructure.persistence.mapper.AftersaleOperationMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * 售后命令幂等记录仓储实现。
 *
 * <p>结论与租约写入用 LambdaUpdateWrapper 显式 set（含 claim_until = NULL）：
 * updateById 默认跳过 null 字段，无法清空租约。</p>
 */
@Repository
@RequiredArgsConstructor
public class AftersaleOperationRepositoryImpl implements AftersaleOperationRepository {

    private final AftersaleOperationMapper operationMapper;

    @Override
    public void save(AftersaleOperation operation) {
        operationMapper.insert(toPO(operation));
    }

    @Override
    public Optional<AftersaleOperation> findByIdempotencyKey(long tenantId, String operationType,
                                                             String idempotencyKey) {
        AftersaleOperationPO po = operationMapper.selectOne(new LambdaQueryWrapper<AftersaleOperationPO>()
                .eq(AftersaleOperationPO::getTenantId, tenantId)
                .eq(AftersaleOperationPO::getOperationType, operationType)
                .eq(AftersaleOperationPO::getIdempotencyKey, idempotencyKey));
        return Optional.ofNullable(po).map(this::toDomain);
    }

    @Override
    public boolean tryClaim(long id, LocalDateTime claimUntil, LocalDateTime now) {
        return operationMapper.update(null, new LambdaUpdateWrapper<AftersaleOperationPO>()
                .eq(AftersaleOperationPO::getId, id)
                .and(w -> w.isNull(AftersaleOperationPO::getClaimUntil)
                        .or().lt(AftersaleOperationPO::getClaimUntil, now))
                .set(AftersaleOperationPO::getClaimUntil, claimUntil)) > 0;
    }

    @Override
    public boolean markSuccess(long id, Long aftersaleId, String resultPayload, LocalDateTime now) {
        return operationMapper.update(null, new LambdaUpdateWrapper<AftersaleOperationPO>()
                .eq(AftersaleOperationPO::getId, id)
                .set(AftersaleOperationPO::getStatus, AftersaleOperation.STATUS_SUCCESS)
                .set(AftersaleOperationPO::getResultCode, "OK")
                .set(AftersaleOperationPO::getResultMessage, "成功")
                .set(AftersaleOperationPO::getResultPayload, resultPayload)
                .set(AftersaleOperationPO::getCompletedAt, now)
                .set(AftersaleOperationPO::getClaimUntil, null)
                .set(aftersaleId != null, AftersaleOperationPO::getAftersaleId, aftersaleId)) > 0;
    }

    @Override
    public boolean markFailedIfProcessing(long id, String resultCode, String resultMessage,
                                          LocalDateTime now) {
        return operationMapper.update(null, new LambdaUpdateWrapper<AftersaleOperationPO>()
                .eq(AftersaleOperationPO::getId, id)
                .eq(AftersaleOperationPO::getStatus, AftersaleOperation.STATUS_PROCESSING)
                .set(AftersaleOperationPO::getStatus, AftersaleOperation.STATUS_FAILED)
                .set(AftersaleOperationPO::getResultCode, resultCode)
                .set(AftersaleOperationPO::getResultMessage, resultMessage)
                .set(AftersaleOperationPO::getCompletedAt, now)
                .set(AftersaleOperationPO::getClaimUntil, null)) > 0;
    }

    private AftersaleOperationPO toPO(AftersaleOperation operation) {
        AftersaleOperationPO po = new AftersaleOperationPO();
        po.setId(operation.getId());
        po.setTenantId(operation.getTenantId());
        po.setShopId(operation.getShopId());
        po.setAftersaleId(operation.getAftersaleId());
        po.setOperationType(operation.getOperationType());
        po.setIdempotencyKey(operation.getIdempotencyKey());
        po.setRequestHash(operation.getRequestHash());
        po.setOperatorType(operation.getOperatorType() == null ? null : operation.getOperatorType().code());
        po.setOperatorId(operation.getOperatorId());
        po.setStatus(operation.getStatus());
        po.setResultCode(operation.getResultCode());
        po.setResultMessage(operation.getResultMessage());
        po.setResultPayload(operation.getResultPayload());
        po.setCompletedAt(operation.getCompletedAt());
        po.setClaimUntil(operation.getClaimUntil());
        return po;
    }

    private AftersaleOperation toDomain(AftersaleOperationPO po) {
        return AftersaleOperation.builder()
                .id(po.getId())
                .tenantId(po.getTenantId())
                .shopId(po.getShopId())
                .aftersaleId(po.getAftersaleId())
                .operationType(po.getOperationType())
                .idempotencyKey(po.getIdempotencyKey())
                .requestHash(po.getRequestHash())
                .operatorType(OperatorType.fromCode(po.getOperatorType()))
                .operatorId(po.getOperatorId())
                .status(po.getStatus())
                .resultCode(po.getResultCode())
                .resultMessage(po.getResultMessage())
                .resultPayload(po.getResultPayload())
                .createdAt(po.getCreatedAt())
                .completedAt(po.getCompletedAt())
                .claimUntil(po.getClaimUntil())
                .build();
    }
}
