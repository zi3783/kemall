package com.kemall.trade.operation.infrastructure.persistence.repository;

import com.kemall.trade.operation.domain.model.OperationStatus;
import com.kemall.trade.operation.domain.model.OperationTriggerType;
import com.kemall.trade.operation.domain.model.OrderOperation;
import com.kemall.trade.operation.domain.model.OrderOperationType;
import com.kemall.trade.operation.domain.repository.OrderOperationRepository;
import com.kemall.trade.operation.infrastructure.persistence.entity.OrderOperationPO;
import com.kemall.trade.operation.infrastructure.persistence.mapper.OrderOperationMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * 订单操作仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class OrderOperationRepositoryImpl implements OrderOperationRepository {

    private final OrderOperationMapper operationMapper;

    @Override
    public void save(OrderOperation operation) {
        operationMapper.insert(toPO(operation));
    }

    @Override
    public void update(OrderOperation operation) {
        operationMapper.updateById(toPO(operation));
    }

    @Override
    public Optional<OrderOperation> findByIdempotencyKey(long tenantId, OrderOperationType type,
                                                         String idempotencyKey) {
        return Optional.ofNullable(operationMapper.selectByIdempotencyKey(
                tenantId, type.code(), idempotencyKey)).map(this::toDomain);
    }

    private OrderOperationPO toPO(OrderOperation operation) {
        OrderOperationPO po = new OrderOperationPO();
        po.setId(operation.getId());
        po.setTenantId(operation.getTenantId());
        po.setShopId(operation.getShopId());
        po.setOrderId(operation.getOrderId());
        po.setOrderGroupId(operation.getOrderGroupId());
        po.setOperationNo(operation.getOperationNo());
        po.setOperationType(operation.getOperationType() == null ? null : operation.getOperationType().code());
        po.setOperationStatus(operation.getOperationStatus() == null ? null : operation.getOperationStatus().code());
        po.setTriggerType(operation.getTriggerType() == null ? null : operation.getTriggerType().code());
        po.setIdempotencyKey(operation.getIdempotencyKey());
        po.setRequestHash(operation.getRequestHash());
        po.setParentOperationId(operation.getParentOperationId());
        po.setOperatorType(operation.getOperatorType());
        po.setOperatorId(operation.getOperatorId());
        po.setResultCode(operation.getResultCode());
        po.setResultMessage(operation.getResultMessage());
        po.setStartedAt(operation.getStartedAt());
        po.setCompletedAt(operation.getCompletedAt());
        return po;
    }

    private OrderOperation toDomain(OrderOperationPO po) {
        return OrderOperation.builder()
                .id(po.getId())
                .tenantId(po.getTenantId())
                .shopId(po.getShopId())
                .orderId(po.getOrderId())
                .orderGroupId(po.getOrderGroupId())
                .operationNo(po.getOperationNo())
                .operationType(OrderOperationType.fromCode(po.getOperationType()))
                .operationStatus(OperationStatus.fromCode(po.getOperationStatus()))
                .triggerType(OperationTriggerType.fromCode(po.getTriggerType()))
                .idempotencyKey(po.getIdempotencyKey())
                .requestHash(po.getRequestHash())
                .parentOperationId(po.getParentOperationId())
                .operatorType(po.getOperatorType())
                .operatorId(po.getOperatorId())
                .resultCode(po.getResultCode())
                .resultMessage(po.getResultMessage())
                .startedAt(po.getStartedAt())
                .completedAt(po.getCompletedAt())
                .createdAt(po.getCreatedAt())
                .updatedAt(po.getUpdatedAt())
                .build();
    }
}
