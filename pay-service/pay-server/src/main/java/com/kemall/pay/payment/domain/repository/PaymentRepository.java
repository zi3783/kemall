package com.kemall.pay.payment.domain.repository;

import com.kemall.pay.payment.domain.model.Payment;

import java.util.Optional;

/**
 * 支付单仓储端口。
 */
public interface PaymentRepository {

    void save(Payment payment);

    /**
     * 更新支付单（乐观锁：版本冲突抛 46016）。
     */
    void update(Payment payment);

    /**
     * 按支付单号查询（uk_payment_no 全局唯一，用于 RPC 结果未知时同身份重放）。
     */
    Optional<Payment> findByPaymentNo(String paymentNo);

    /**
     * 按支付单号锁定查询（关闭前需串行化）。
     */
    Optional<Payment> findByPaymentNoForUpdate(String paymentNo);

    /**
     * 按订单锁定查询（uk_tenant_order），关单路径据此判断支付单是否已创建：
     * 不存在时唯一索引上的锁定读会与并发创建插入互相阻塞，从而不依赖时间窗口。
     */
    Optional<Payment> findByOrderForUpdate(long tenantId, long orderId);
}
