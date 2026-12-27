package com.kemall.trade.order.domain.repository;

import com.kemall.trade.order.domain.model.RefundOrder;

import java.util.Optional;

/**
 * 退款单仓储端口。
 */
public interface RefundOrderRepository {

    /**
     * 新建退款单（含明细，同一本地事务）。
     */
    void save(RefundOrder refundOrder);

    /**
     * 更新退款单状态（含 pay_refund_no 回写）。
     */
    void update(RefundOrder refundOrder);

    Optional<RefundOrder> findByIdForUpdate(long refundOrderId);

    /**
     * 按主键查询（含明细，非锁定读）：退款结果事件消费时定位退款单。
     */
    Optional<RefundOrder> findById(long refundOrderId);

    /**
     * 按业务幂等键查询（uk_refund_idempotency）。
     */
    Optional<RefundOrder> findByIdempotencyKey(long tenantId, String idempotencyKey);
}
