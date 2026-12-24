package com.kemall.marketing.coupon.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.marketing.coupon.domain.model.CouponOperation;
import com.kemall.marketing.coupon.domain.model.CouponOperationStatus;
import com.kemall.marketing.coupon.domain.model.CouponOperationType;
import com.kemall.marketing.coupon.domain.model.OperatorType;
import com.kemall.marketing.coupon.domain.repository.CouponOperationRepository;
import com.kemall.marketing.coupon.infrastructure.persistence.entity.CouponOperationPO;
import com.kemall.marketing.coupon.infrastructure.persistence.mapper.CouponOperationMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * 优惠券操作幂等记录仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class CouponOperationRepositoryImpl implements CouponOperationRepository {

    private final CouponOperationMapper mapper;

    @Override
    public void save(CouponOperation operation) {
        CouponOperationPO po = toPO(operation);
        po.setId(operation.getId() == null ? IdWorker.getId() : operation.getId());
        mapper.insert(po);
        operation.setId(po.getId());
    }

    @Override
    public Optional<CouponOperation> findByIdempotencyKey(long tenantId, CouponOperationType operationType,
                                                          String idempotencyKey) {
        return Optional.ofNullable(toDomain(
                mapper.findByIdempotencyKey(tenantId, operationType.code(), idempotencyKey)));
    }

    private CouponOperationPO toPO(CouponOperation o) {
        CouponOperationPO po = new CouponOperationPO();
        po.setId(o.getId());
        po.setTenantId(o.getTenantId());
        po.setCouponId(o.getCouponId());
        po.setOperationType(o.getOperationType() == null ? null : o.getOperationType().code());
        po.setIdempotencyKey(o.getIdempotencyKey());
        po.setRequestHash(o.getRequestHash());
        po.setOrderNo(o.getOrderNo());
        po.setOperatorType(o.getOperatorType() == null ? null : o.getOperatorType().code());
        po.setOperatorId(o.getOperatorId());
        po.setStatus(o.getStatus() == null ? null : o.getStatus().code());
        po.setResultJson(o.getResultJson());
        po.setErrorCode(o.getErrorCode());
        po.setErrorMessage(o.getErrorMessage());
        po.setProcessingStartedAt(o.getProcessingStartedAt());
        po.setCompletedAt(o.getCompletedAt());
        return po;
    }

    private CouponOperation toDomain(CouponOperationPO po) {
        if (po == null) {
            return null;
        }
        return CouponOperation.builder()
                .id(po.getId())
                .tenantId(po.getTenantId() == null ? 0L : po.getTenantId())
                .couponId(po.getCouponId() == null ? 0L : po.getCouponId())
                .operationType(CouponOperationType.fromCode(po.getOperationType()))
                .idempotencyKey(po.getIdempotencyKey())
                .requestHash(po.getRequestHash())
                .orderNo(po.getOrderNo())
                .operatorType(OperatorType.fromCode(po.getOperatorType()))
                .operatorId(po.getOperatorId())
                .status(CouponOperationStatus.fromCode(po.getStatus()))
                .resultJson(po.getResultJson())
                .errorCode(po.getErrorCode())
                .errorMessage(po.getErrorMessage())
                .processingStartedAt(po.getProcessingStartedAt())
                .completedAt(po.getCompletedAt())
                .createdAt(po.getCreatedAt())
                .updatedAt(po.getUpdatedAt())
                .build();
    }
}
