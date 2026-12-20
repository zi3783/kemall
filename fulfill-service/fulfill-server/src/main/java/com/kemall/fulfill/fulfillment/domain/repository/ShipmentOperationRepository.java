package com.kemall.fulfill.fulfillment.domain.repository;

import com.kemall.fulfill.fulfillment.domain.model.ShipmentOperation;

import java.util.Optional;

/**
 * 发货操作幂等记录仓储端口。
 */
public interface ShipmentOperationRepository {

    /**
     * 按幂等身份查询：uk_tenant_operation_key(tenant_id, operation_type, idempotency_key)。
     */
    Optional<ShipmentOperation> findByKey(long tenantId, int operationType, String idempotencyKey);

    void save(ShipmentOperation operation);

    /**
     * 更新操作结果（状态/包裹/结果快照）。
     */
    void update(ShipmentOperation operation);
}
