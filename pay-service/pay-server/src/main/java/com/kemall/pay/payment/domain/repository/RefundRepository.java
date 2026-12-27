package com.kemall.pay.payment.domain.repository;

import com.kemall.pay.payment.domain.model.Refund;

import java.util.List;
import java.util.Optional;

/**
 * 退款单仓储端口。
 */
public interface RefundRepository {

    void save(Refund refund);

    void update(Refund refund);

    Optional<Refund> findByRefundNo(String refundNo);

    Optional<Refund> findByRefundNoForUpdate(String refundNo);

    Optional<Refund> findByIdForUpdate(long refundId);

    /**
     * 按 Trade 退款单业务身份查询（uk_tenant_trade_refund_order）。
     */
    Optional<Refund> findByTradeRefundOrder(long tenantId, long tradeRefundOrderId);

    /**
     * 按状态扫描退款单（未知结果收敛任务用），按更新时间升序。
     */
    List<Refund> findByStatus(int status, int limit);

    /**
     * 按 Trade 退款单锁定读（同身份并发退款串行化）。
     */
    Optional<Refund> findByTradeRefundOrderForUpdate(long tenantId, long tradeRefundOrderId);
}
