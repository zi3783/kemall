/**
 * 订单操作子域基础设施层：持久化（PO/Mapper/Repository 实现），
 * 幂等唯一键由 uk_operation_idempotency(tenant_id, operation_type, idempotency_key) 兜底。
 */
package com.kemall.trace.operation.infrastructure;
