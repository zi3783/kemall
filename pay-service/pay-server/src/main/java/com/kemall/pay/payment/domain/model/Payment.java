package com.kemall.pay.payment.domain.model;

import com.kemall.pay.payment.domain.exception.PayBusinessException;
import com.kemall.pay.payment.domain.exception.PayErrorCode;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 支付单聚合根（pay_db.payment）。
 *
 * <p>一个 Trade 订单对应<b>唯一</b>支付单（uk_tenant_order），重新支付复用本支付单并新增
 * {@link PaymentAttempt}；Trade 侧 order_payment_record 与 payment_attempt 一一对应。</p>
 *
 * <p>创建与关闭的竞态由创建/关单两条路径在同一张 payment 行上的唯一键 + 锁定读串行化，
 * 聚合内不持有跨聚合状态。</p>
 */
public class Payment {

    private Long id;

    private Long tenantId;

    private String paymentNo;

    private Long orderId;

    private String orderNo;

    /** 用户选择的支付方式，创建时为空，发起支付时回填 */
    private String paymentMethod;

    private String currency;

    /** 应付金额（分） */
    private Long amount;

    /** 成功支付金额（分） */
    private Long paidAmount;

    /** 退款处理中占用金额（分） */
    private Long refundingAmount;

    /** 已成功退款金额（分） */
    private Long refundedAmount;

    private PaymentStatus status;

    private LocalDateTime paidAt;

    private LocalDateTime closedAt;

    private String remark;

    /** 乐观锁版本号（pay_db.payment.version） */
    private Integer version;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    /**
     * 创建支付单。
     *
     * @param initialStatus 创建时的状态：正常为 0 待支付；若关单意图已先行登记则为 4 已关闭
     */
    public static Payment create(Long id, Long tenantId, Long orderId, String orderNo,
                                 String currency, long amount, String paymentNo,
                                 PaymentStatus initialStatus, String remark) {
        if (tenantId == null || tenantId <= 0 || orderId == null || orderId <= 0) {
            throw new PayBusinessException(PayErrorCode.PAY_ORDER_REQUIRED,
                    Map.of("tenantId", String.valueOf(tenantId), "orderId", String.valueOf(orderId)));
        }
        if (orderNo == null || orderNo.isBlank()) {
            throw new PayBusinessException(PayErrorCode.PAY_ORDER_REQUIRED, Map.of("rule", "orderNo required"));
        }
        if (currency == null || currency.isBlank()) {
            throw new PayBusinessException(PayErrorCode.PAY_AMOUNT_INVALID, Map.of("rule", "currency required"));
        }
        if (amount <= 0) {
            throw new PayBusinessException(PayErrorCode.PAY_AMOUNT_INVALID, Map.of("amount", amount));
        }
        Payment payment = new Payment();
        payment.id = id;
        payment.tenantId = tenantId;
        payment.orderId = orderId;
        payment.orderNo = orderNo;
        payment.currency = currency;
        payment.amount = amount;
        payment.paymentNo = paymentNo;
        payment.paidAmount = 0L;
        payment.refundingAmount = 0L;
        payment.refundedAmount = 0L;
        payment.status = initialStatus == null ? PaymentStatus.UNPAID : initialStatus;
        payment.version = 0;
        if (payment.status.isClosed()) {
            payment.closedAt = LocalDateTime.now();
            payment.remark = remark;
        }
        return payment;
    }

    /**
     * 持久化重建：完整恢复金额累计与状态（create 会重置累计字段，不可用于重建）。
     */
    public static Payment restore(Long id, Long tenantId, String paymentNo, Long orderId, String orderNo,
                                  String paymentMethod, String currency, Long amount, Long paidAmount,
                                  Long refundingAmount, Long refundedAmount, Integer status,
                                  LocalDateTime paidAt, LocalDateTime closedAt, String remark, Integer version) {
        Payment payment = new Payment();
        payment.id = id;
        payment.tenantId = tenantId;
        payment.paymentNo = paymentNo;
        payment.orderId = orderId;
        payment.orderNo = orderNo;
        payment.paymentMethod = paymentMethod;
        payment.currency = currency;
        payment.amount = amount;
        payment.paidAmount = paidAmount == null ? 0L : paidAmount;
        payment.refundingAmount = refundingAmount == null ? 0L : refundingAmount;
        payment.refundedAmount = refundedAmount == null ? 0L : refundedAmount;
        payment.status = PaymentStatus.fromCode(status);
        payment.paidAt = paidAt;
        payment.closedAt = closedAt;
        payment.remark = remark;
        payment.version = version == null ? 0 : version;
        return payment;
    }

    /**
     * 关闭支付单（幂等）：
     * <ul>
     *   <li>已关闭 → 直接返回（重复关闭不改变任何字段）；</li>
     *   <li>已支付/已退款 → 拒绝（只能走退款）；</li>
     *   <li>待支付/处理中 → 置 4 已关闭并记录关闭时间与原因。</li>
     * </ul>
     */
    public void close(Integer reasonType) {
        if (status.isClosed()) {
            return;
        }
        if (status.isPaid()) {
            throw new PayBusinessException(PayErrorCode.PAY_CLOSE_CONFLICT,
                    Map.of("paymentNo", String.valueOf(paymentNo), "status", status.code()));
        }
        this.status = PaymentStatus.CLOSED;
        this.closedAt = LocalDateTime.now();
        this.remark = closeReasonText(reasonType);
    }

    /**
     * 关闭原因文本：1超时关闭 2用户取消 3商家取消 4平台取消。
     */
    public static String closeReasonText(Integer reasonType) {
        if (reasonType == null) {
            return "关闭支付单";
        }
        return switch (reasonType) {
            case 1 -> "支付超时关闭";
            case 2 -> "用户取消关闭";
            case 3 -> "商家取消关闭";
            case 4 -> "平台取消关闭";
            default -> throw new PayBusinessException(PayErrorCode.PAY_CLOSE_REASON_INVALID,
                    Map.of("reasonType", reasonType));
        };
    }

    /**
     * 关单意图先于支付单创建：新建的支付单直接进入关闭态（创建即关闭）。
     */
    public void closeByPreRegisteredIntent() {
        if (status.isClosed()) {
            return;
        }
        if (status.isPaid()) {
            throw new PayBusinessException(PayErrorCode.PAY_CLOSE_CONFLICT,
                    Map.of("paymentNo", String.valueOf(paymentNo), "status", status.code()));
        }
        this.status = PaymentStatus.CLOSED;
        this.closedAt = LocalDateTime.now();
        this.remark = "关单意图先登记，支付单创建即关闭";
    }

    public boolean isClosable() {
        return status.isClosable();
    }

    public boolean isPaid() {
        return status.isPaid();
    }

    public boolean isClosed() {
        return status.isClosed();
    }

    /**
     * 标记支付成功：只有当前为 0 待支付 / 1 处理中 时可推进。
     *
     * <p>成功后 {@code paidAmount += delta}，标记支付时间；已有关闭/退款操作会在上游被拒。</p>
     */
    public void markPaid(long delta) {
        if (status == PaymentStatus.SUCCESS || status == PaymentStatus.PARTIALLY_REFUNDED
                || status == PaymentStatus.REFUNDED) {
            throw new PayBusinessException(PayErrorCode.PAY_EXECUTE_CONFLICT,
                    Map.of("paymentNo", String.valueOf(paymentNo), "status", status.code(),
                            "rule", "already paid or refunded"));
        }
        if (status == PaymentStatus.CLOSED) {
            throw new PayBusinessException(PayErrorCode.PAY_CLOSE_CONFLICT,
                    Map.of("paymentNo", String.valueOf(paymentNo), "rule", "closed payment cannot be paid"));
        }
        if (delta <= 0 || (paidAmount == null ? 0 : paidAmount) + delta > amount) {
            throw new PayBusinessException(PayErrorCode.PAY_AMOUNT_INVALID,
                    Map.of("paymentNo", String.valueOf(paymentNo), "delta", delta,
                            "paidAmount", String.valueOf(paidAmount), "amount", amount));
        }
        this.paidAmount = (paidAmount == null ? 0L : paidAmount) + delta;
        if (this.paidAmount >= this.amount) {
            this.status = PaymentStatus.SUCCESS;
        }
        this.paidAt = LocalDateTime.now();
    }

    /**
     * 标记处理中（已向执行方发起支付，结果未知）：0 待支付 → 1 处理中。
     */
    public void markCharging(String paymentMethod) {
        if (status != PaymentStatus.UNPAID) {
            throw new PayBusinessException(PayErrorCode.PAY_EXECUTE_CONFLICT,
                    Map.of("paymentNo", String.valueOf(paymentNo), "current", status.code()));
        }
        this.status = PaymentStatus.CHARGING;
        this.paymentMethod = paymentMethod;
    }

    /**
     * 标记明确失败（本 attempt 失败，但不影响后续重新支付 attempt）。
     *
     * <p>payment 聚合本身不会停留 FAILED：只有所有 attempt 都耗尽（可配置最大重试次数）
     * 才会把 payment 置 FAILED。单次 attempt 失败后 payment 仍保持可重新支付状态——
     * 这里仅在本 attempt 是最后一个 attempt 时标记 FAILED。</p>
     */
    public void markFailed() {
        if (status == PaymentStatus.SUCCESS || status == PaymentStatus.PARTIALLY_REFUNDED
                || status == PaymentStatus.REFUNDED || status == PaymentStatus.CLOSED) {
            return; // 已终态，跳过
        }
        this.status = PaymentStatus.FAILED;
    }

    // ------------------------------------------------------------------
    // 退款资金：预占 → 成功转入已退 / 失败释放
    // ------------------------------------------------------------------

    /**
     * 预占退款金额：{@code refunding_amount += delta}。
     *
     * <p>约束 {@code refunded + refunding + delta <= paid}（与 DB CHECK 一致），
     * 只有资金已到手（2 成功 / 5 部分退款）才允许预占。预占阶段不改变 payment.status，
     * 避免退款失败时状态来回抖动。</p>
     */
    public void reserveRefund(long delta) {
        if (!(status == PaymentStatus.SUCCESS || status == PaymentStatus.PARTIALLY_REFUNDED)) {
            throw new PayBusinessException(PayErrorCode.PAY_REFUND_CONFLICT,
                    Map.of("paymentNo", String.valueOf(paymentNo), "status", status.code(),
                            "rule", "only paid payment can refund"));
        }
        if (delta <= 0) {
            throw new PayBusinessException(PayErrorCode.PAY_AMOUNT_INVALID, Map.of("delta", delta));
        }
        long refunding = refundingAmount == null ? 0L : refundingAmount;
        long refunded = refundedAmount == null ? 0L : refundedAmount;
        long paid = paidAmount == null ? 0L : paidAmount;
        if (refunded + refunding + delta > paid) {
            throw new PayBusinessException(PayErrorCode.PAY_REFUND_AMOUNT_EXCEEDED,
                    Map.of("paymentNo", String.valueOf(paymentNo), "delta", delta,
                            "refunded", refunded, "refunding", refunding, "paid", paid));
        }
        this.refundingAmount = refunding + delta;
    }

    /**
     * 退款成功结算：预占转已退，{@code refunding_amount -= delta; refunded_amount += delta}。
     *
     * <p>结算后按累计已退判定 5 部分退款 / 6 全额退款。</p>
     */
    public void commitRefund(long delta) {
        long refunding = refundingAmount == null ? 0L : refundingAmount;
        long refunded = refundedAmount == null ? 0L : refundedAmount;
        if (delta <= 0 || refunding < delta) {
            throw new PayBusinessException(PayErrorCode.PAY_REFUND_AMOUNT_EXCEEDED,
                    Map.of("paymentNo", String.valueOf(paymentNo), "delta", delta,
                            "refunding", refunding, "rule", "reservation insufficient"));
        }
        this.refundingAmount = refunding - delta;
        this.refundedAmount = refunded + delta;
        long paid = paidAmount == null ? 0L : paidAmount;
        this.status = this.refundedAmount >= paid
                ? PaymentStatus.REFUNDED
                : PaymentStatus.PARTIALLY_REFUNDED;
    }

    /**
     * 退款明确失败：释放预占，{@code refunding_amount -= delta}，状态不变。
     */
    public void releaseRefund(long delta) {
        long refunding = refundingAmount == null ? 0L : refundingAmount;
        this.refundingAmount = Math.max(0L, refunding - Math.max(0L, delta));
    }

    public Long getId() {
        return id;
    }

    public Long getTenantId() {
        return tenantId;
    }

    public String getPaymentNo() {
        return paymentNo;
    }

    public Long getOrderId() {
        return orderId;
    }

    public String getOrderNo() {
        return orderNo;
    }

    public String getPaymentMethod() {
        return paymentMethod;
    }

    public String getCurrency() {
        return currency;
    }

    public Long getAmount() {
        return amount;
    }

    public Long getPaidAmount() {
        return paidAmount;
    }

    public Long getRefundingAmount() {
        return refundingAmount;
    }

    public Long getRefundedAmount() {
        return refundedAmount;
    }

    public PaymentStatus getStatus() {
        return status;
    }

    public LocalDateTime getPaidAt() {
        return paidAt;
    }

    public LocalDateTime getClosedAt() {
        return closedAt;
    }

    public String getRemark() {
        return remark;
    }

    public Integer getVersion() {
        return version;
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
