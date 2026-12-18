package com.kemall.trace.order.domain.model;

import com.kemall.trace.order.domain.exception.OrderBusinessException;
import com.kemall.trace.order.domain.exception.OrderErrorCode;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 订单支付关联记录（order_payment_record），TradeOrder 聚合内的实体。
 *
 * <p>{@code paymentNo} 为 Pay 服务跨服务单号投影；退款幂等由 refund_order
 * （uk_refund_idempotency）承担，本实体不再保存退款单号。
 * 同一订单多次支付尝试以 {@code paymentAttemptNo} 区分（对应唯一键）。</p>
 */
public class OrderPaymentRecord {

    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long orderId;

    /** Pay 服务支付单号 */
    private String paymentNo;

    /** 支付尝试序号，从 1 递增（对应唯一键 tenant_id + order_id + payment_attempt_no） */
    private Integer paymentAttemptNo;

    /** 本次应收金额（分） */
    private Long paymentAmount;

    /** 已支付金额（分） */
    private Long paidAmount;

    /** 已退款金额（分） */
    private Long refundedAmount;

    /** 退款处理中金额（分），Pay 侧退款预占的同步投影 */
    private Long refundingAmount;

    private PaymentRecordStatus paymentStatus;

    private LocalDateTime paidAt;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    public static OrderPaymentRecord create(Long id, Long tenantId, Long shopId, Long orderId,
                                            String paymentNo, int paymentAttemptNo,
                                            long paymentAmount) {
        if (paymentAmount < 0) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_PAYMENT_RECORD_INVALID);
        }
        OrderPaymentRecord record = new OrderPaymentRecord();
        record.id = id;
        record.tenantId = tenantId;
        record.shopId = shopId;
        record.orderId = orderId;
        record.paymentNo = paymentNo;
        record.paymentAttemptNo = paymentAttemptNo;
        record.paymentAmount = paymentAmount;
        record.paidAmount = 0L;
        record.refundedAmount = 0L;
        record.refundingAmount = 0L;
        record.paymentStatus = PaymentRecordStatus.UNPAID;
        return record;
    }

    /**
     * 创建支付占位记录（下单 Confirm 阶段，与订单 10→20 同一本地事务）。
     *
     * <p>占位态 8「支付单创建中」paymentNo 为空：取消/超时流程因此总能读到一条支付记录，
     * 不必等待 Pay 侧支付单创建完成，也不需要靠时间窗口判断「支付单是否已创建」。
     * 由 {@code PAYMENT_CREATED} 事件按订单号 + 支付尝试序号终结。</p>
     */
    public static OrderPaymentRecord createPlaceholder(Long id, Long tenantId, Long shopId, Long orderId,
                                                       int paymentAttemptNo, long paymentAmount) {
        OrderPaymentRecord record = create(id, tenantId, shopId, orderId, null, paymentAttemptNo, paymentAmount);
        record.paymentStatus = PaymentRecordStatus.CREATE_PENDING;
        return record;
    }

    /**
     * 支付单创建结果回写（终结 8 占位）：绑定 Pay 支付单号并写入投影状态。
     *
     * @param target 由 Pay 支付单状态投影：4已关闭 → 3关闭；其余 → 0待支付
     * @return true 本次完成终结；false 表示记录已被关单/支付链路推进（重复事件幂等忽略）
     */
    public boolean completePlaceholder(String paymentNo, PaymentRecordStatus target) {
        if (this.paymentStatus != PaymentRecordStatus.CREATE_PENDING) {
            return false;
        }
        if (paymentNo != null && !paymentNo.isBlank()) {
            this.paymentNo = paymentNo;
        }
        this.paymentStatus = target;
        return true;
    }

    /**
     * 进入支付中：0 待支付 → 1 支付中。
     */
    public void markCharging() {
        assertStatus(PaymentRecordStatus.UNPAID);
        this.paymentStatus = PaymentRecordStatus.CHARGING;
    }

    /**
     * 支付成功：1 支付中（或 0 直接成功）→ 2 成功，回写实付金额与时间。
     */
    public void markSuccess(long paidAmount, LocalDateTime paidAt) {
        assertStatus(PaymentRecordStatus.CHARGING, PaymentRecordStatus.UNPAID);
        if (paidAmount < 0 || paidAmount > paymentAmount) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_PAYMENT_RECORD_INVALID);
        }
        this.paidAmount = paidAmount;
        this.paidAt = paidAt;
        this.paymentStatus = PaymentRecordStatus.SUCCESS;
    }

    /**
     * 关闭支付单：0/1 → 3 关闭（超时关闭、取消场景）。
     */
    public void markClosed() {
        assertStatus(PaymentRecordStatus.UNPAID, PaymentRecordStatus.CHARGING);
        this.paymentStatus = PaymentRecordStatus.CLOSED;
    }

    /**
     * 支付失败：0/1 → 4 失败。
     */
    public void markFailed() {
        assertStatus(PaymentRecordStatus.UNPAID, PaymentRecordStatus.CHARGING);
        this.paymentStatus = PaymentRecordStatus.FAILED;
    }

    /**
     * 进入退款中：2 成功 → 5 退款中。
     */
    public void startRefund() {
        assertStatus(PaymentRecordStatus.SUCCESS);
        this.paymentStatus = PaymentRecordStatus.REFUNDING;
    }

    /**
     * 退款结果回写：5/6 → 6 部分退款 / 7 已退款（按累计退款额判定）。
     * 退款单号幂等由 refund_order 层承担。
     */
    public void applyRefund(long refundAmount) {
        assertStatus(PaymentRecordStatus.REFUNDING, PaymentRecordStatus.PARTIALLY_REFUNDED);
        if (refundAmount <= 0 || refundedAmount + refundAmount > paidAmount) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_REFUND_EXCEED_LIMIT);
        }
        this.refundedAmount += refundAmount;
        this.paymentStatus = refundedAmount == paidAmount
                ? PaymentRecordStatus.REFUNDED
                : PaymentRecordStatus.PARTIALLY_REFUNDED;
    }

    /**
     * 持久化重建：完整恢复支付/退款累计字段（create 会重置退款字段，不可用于重建）。
     */
    public static OrderPaymentRecord restore(Long id, Long tenantId, Long shopId, Long orderId,
                                            String paymentNo, Integer paymentAttemptNo,
                                            Long paymentAmount, Long paidAmount, Long refundedAmount,
                                            Long refundingAmount, Integer paymentStatus,
                                            LocalDateTime paidAt) {
        OrderPaymentRecord record = new OrderPaymentRecord();
        record.id = id;
        record.tenantId = tenantId;
        record.shopId = shopId;
        record.orderId = orderId;
        record.paymentNo = paymentNo;
        record.paymentAttemptNo = paymentAttemptNo == null ? 1 : paymentAttemptNo;
        record.paymentAmount = paymentAmount == null ? 0L : paymentAmount;
        record.paidAmount = paidAmount == null ? 0L : paidAmount;
        record.refundedAmount = refundedAmount == null ? 0L : refundedAmount;
        record.refundingAmount = refundingAmount == null ? 0L : refundingAmount;
        record.paymentStatus = PaymentRecordStatus.fromCode(paymentStatus);
        record.paidAt = paidAt;
        return record;
    }

    /**
     * 是否处于可退款区间：2 成功 / 5 退款中 / 6 部分退款。
     */
    public boolean isRefundable() {
        return paymentStatus == PaymentRecordStatus.SUCCESS
                || paymentStatus == PaymentRecordStatus.REFUNDING
                || paymentStatus == PaymentRecordStatus.PARTIALLY_REFUNDED;
    }

    private void assertStatus(PaymentRecordStatus... expected) {
        for (PaymentRecordStatus status : expected) {
            if (this.paymentStatus == status) {
                return;
            }
        }
        throw new OrderBusinessException(OrderErrorCode.ORDER_PAYMENT_RECORD_STATUS_INVALID,
                Map.of("paymentNo", String.valueOf(paymentNo),
                        "status", String.valueOf(paymentStatus)));
    }

    public Long getId() {
        return id;
    }

    public Long getTenantId() {
        return tenantId;
    }

    public Long getShopId() {
        return shopId;
    }

    public Long getOrderId() {
        return orderId;
    }

    public String getPaymentNo() {
        return paymentNo;
    }

    public void setPaymentNo(String paymentNo) {
        this.paymentNo = paymentNo;
    }

    public Integer getPaymentAttemptNo() {
        return paymentAttemptNo;
    }

    public Long getPaymentAmount() {
        return paymentAmount;
    }

    public Long getPaidAmount() {
        return paidAmount;
    }

    public Long getRefundedAmount() {
        return refundedAmount;
    }

    public Long getRefundingAmount() {
        return refundingAmount;
    }

    public PaymentRecordStatus getPaymentStatus() {
        return paymentStatus;
    }

    public LocalDateTime getPaidAt() {
        return paidAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
