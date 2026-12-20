package com.kemall.fulfill.fulfillment.infrastructure.persistence.repository;

import com.kemall.fulfill.fulfillment.domain.model.ShipmentOperation;
import com.kemall.fulfill.fulfillment.domain.model.ShipmentOperationStatus;
import com.kemall.fulfill.fulfillment.domain.model.ShipmentOperationType;
import com.kemall.fulfill.fulfillment.domain.repository.ShipmentOperationRepository;
import com.kemall.fulfill.fulfillment.infrastructure.persistence.entity.ShipmentOperationPO;
import com.kemall.fulfill.fulfillment.infrastructure.persistence.mapper.ShipmentOperationMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * 发货操作幂等记录仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class ShipmentOperationRepositoryImpl implements ShipmentOperationRepository {

    private final ShipmentOperationMapper operationMapper;

    @Override
    public Optional<ShipmentOperation> findByKey(long tenantId, int operationType, String idempotencyKey) {
        return Optional.ofNullable(operationMapper.selectByKey(tenantId, operationType, idempotencyKey))
                .map(this::toDomain);
    }

    @Override
    public void save(ShipmentOperation operation) {
        operationMapper.insert(toPO(operation));
    }

    @Override
    public void update(ShipmentOperation operation) {
        operationMapper.updateById(toPO(operation));
    }

    private ShipmentOperationPO toPO(ShipmentOperation operation) {
        ShipmentOperationPO po = new ShipmentOperationPO();
        po.setId(operation.getId());
        po.setTenantId(operation.getTenantId());
        po.setShopId(operation.getShopId());
        po.setOperationType(operation.getOperationType() == null ? null : operation.getOperationType().code());
        po.setIdempotencyKey(operation.getIdempotencyKey());
        po.setRequestHash(operation.getRequestHash());
        po.setFulfillmentOrderId(operation.getFulfillmentOrderId());
        po.setShipmentId(operation.getShipmentId());
        po.setStatus(operation.getStatus() == null ? null : operation.getStatus().code());
        po.setResponseSnapshot(operation.getResponseSnapshot());
        po.setErrorCode(operation.getErrorCode());
        po.setErrorMessage(operation.getErrorMessage());
        po.setCreatedAt(operation.getCreatedAt());
        po.setCompletedAt(operation.getCompletedAt());
        return po;
    }

    private ShipmentOperation toDomain(ShipmentOperationPO po) {
        return ShipmentOperation.builder()
                .id(po.getId())
                .tenantId(po.getTenantId())
                .shopId(po.getShopId())
                .operationType(toOperationType(po.getOperationType()))
                .idempotencyKey(po.getIdempotencyKey())
                .requestHash(po.getRequestHash())
                .fulfillmentOrderId(po.getFulfillmentOrderId())
                .shipmentId(po.getShipmentId())
                .status(toStatus(po.getStatus()))
                .responseSnapshot(po.getResponseSnapshot())
                .errorCode(po.getErrorCode())
                .errorMessage(po.getErrorMessage())
                .createdAt(po.getCreatedAt())
                .completedAt(po.getCompletedAt())
                .build();
    }

    private ShipmentOperationType toOperationType(Integer code) {
        if (code == null) {
            return null;
        }
        for (ShipmentOperationType type : ShipmentOperationType.values()) {
            if (type.code() == code) {
                return type;
            }
        }
        return null;
    }

    private ShipmentOperationStatus toStatus(Integer code) {
        if (code == null) {
            return null;
        }
        for (ShipmentOperationStatus status : ShipmentOperationStatus.values()) {
            if (status.code() == code) {
                return status;
            }
        }
        return null;
    }
}
