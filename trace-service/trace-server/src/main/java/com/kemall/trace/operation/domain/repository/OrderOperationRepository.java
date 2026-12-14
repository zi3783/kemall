package com.kemall.trace.operation.domain.repository;

import com.kemall.trace.operation.domain.model.OrderOperation;
import com.kemall.trace.operation.domain.model.OrderOperationType;

import java.util.Optional;

/**
 * 订单操作聚合仓储端口。
 */
public interface OrderOperationRepository {

    void save(OrderOperation operation);

    void update(OrderOperation operation);

    /**
     * 按幂等身份查询：tenant_id + operation_type + idempotency_key。
     */
    Optional<OrderOperation> findByIdempotencyKey(long tenantId, OrderOperationType type, String idempotencyKey);
}
