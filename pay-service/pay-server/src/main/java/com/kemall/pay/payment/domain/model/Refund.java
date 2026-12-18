package com.kemall.pay.payment.domain.model;

import com.kemall.pay.payment.domain.exception.PayBusinessException;
import com.kemall.pay.payment.domain.exception.PayErrorCode;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 退款单聚合根（pay_db.refund）。
 *
 * <p>与 Trade 侧 refund_order 一一对应：{@code (tenant_id, trade_refund_order_id)} 唯一，
 * 是跨服务幂等的业务身份；{@code refund_no} 为 Pay 侧单号。</p>
 *
 * <p>资金预占由 {@link Payment#reserveRefund(long)} 承担，本聚合只管退款单自身状态，
 * 结算时由应用服务在<b>同一事务</b>内推进 payment 与 refund。</p>
 */
public class Refund {

    private Long id;

    private Long tenantId;

    private String refundNo;

    /** Trade 退款单 ID（uk_tenant_trade_refund_order） */
    private Long tradeRefundOrderId;

    /** Trade 退款单号 */
    private String tradeRefundNo;

    private Long paymentId;

    private String paymentNo;

    private String currency;

    /** 退款金额（分） */
    private Long refundAmount;

    private RefundStatus status;

    private LocalDateTime successAt;

    private String remark;

    private Integer version;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    /**
     * 新建退款单：初始为 1 处理中（本次调用立即进入执行）。
     */
    public static Refund create(Long id, Long tenantId, String refundNo, Long tradeRefundOrderId,
                                String tradeRefundNo, Long paymentId, String paymentNo,
                                String currency, long refundAmount, String remark) {
        if (tenantId == null || tenantId <= 0 || paymentId == null || paymentId <= 0) {
            throw new PayBusinessException(PayErrorCode.PAY_ORDER_REQUIRED,
                    Map.of("rule", "refund requires payment"));
        }
        if (tradeRefundOrderId == null || tradeRefundOrderId <= 0) {
            throw new PayBusinessException(PayErrorCode.PAY_ORDER_REQUIRED,
                    Map.of("rule", "tradeRefundOrderId required"));
        }
        if (tradeRefundNo == null || tradeRefundNo.isBlank()) {
            throw new PayBusinessException(PayErrorCode.PAY_ORDER_REQUIRED,
                    Map.of("rule", "tradeRefundNo required"));
        }
        if (refundAmount <= 0) {
            throw new PayBusinessException(PayErrorCode.PAY_AMOUNT_INVALID, Map.of("refundAmount", refundAmount));
        }
        Refund refund = new Refund();
        refund.id = id;
        refund.tenantId = tenantId;
        refund.refundNo = refundNo;
        refund.tradeRefundOrderId = tradeRefundOrderId;
        refund.tradeRefundNo = tradeRefundNo;
        refund.paymentId = paymentId;
        refund.paymentNo = paymentNo;
        refund.currency = currency;
        refund.refundAmount = refundAmount;
        refund.status = RefundStatus.PROCESSING;
        refund.remark = remark;
        refund.version = 0;
        return refund;
    }

    /**
     * 持久化重建。
     */
    public static Refund restore(Long id, Long tenantId, String refundNo, Long tradeRefundOrderId,
                                 String tradeRefundNo, Long paymentId, String paymentNo, String currency,
                                 Long refundAmount, Integer status, LocalDateTime successAt,
                                 String remark, Integer version) {
        Refund refund = new Refund();
        refund.id = id;
        refund.tenantId = tenantId;
        refund.refundNo = refundNo;
        refund.tradeRefundOrderId = tradeRefundOrderId;
        refund.tradeRefundNo = tradeRefundNo;
        refund.paymentId = paymentId;
        refund.paymentNo = paymentNo;
        refund.currency = currency;
        refund.refundAmount = refundAmount;
        refund.status = RefundStatus.fromCode(status);
        refund.successAt = successAt;
        refund.remark = remark;
        refund.version = version == null ? 0 : version;
        return refund;
    }

    /**
     * 标记处理中：0 待退款 / 5 结果未知 → 1 处理中（重新发起执行）。
     */
    public void markProcessing() {
        if (status == RefundStatus.SUCCESS || status == RefundStatus.FAILED || status == RefundStatus.CLOSED) {
            throw new PayBusinessException(PayErrorCode.PAY_REFUND_STATUS_INVALID,
                    Map.of("refundNo", String.valueOf(refundNo), "status", status.code()));
        }
        if (status != RefundStatus.PENDING && status != RefundStatus.UNKNOWN) {
            return;
        }
        this.status = RefundStatus.PROCESSING;
    }

    /**
     * 退款成功：1 处理中 → 2 退款成功。
     */
    public void markSuccess() {
        if (status != RefundStatus.PROCESSING) {
            throw new PayBusinessException(PayErrorCode.PAY_REFUND_STATUS_INVALID,
                    Map.of("refundNo", String.valueOf(refundNo), "status", status.code(),
                            "target", RefundStatus.SUCCESS.code()));
        }
        this.status = RefundStatus.SUCCESS;
        this.successAt = LocalDateTime.now();
    }

    /**
     * 明确失败：1 处理中 → 3 明确失败（调用方负责释放 payment 预占）。
     */
    public void markFailed(String remark) {
        if (status != RefundStatus.PROCESSING) {
            throw new PayBusinessException(PayErrorCode.PAY_REFUND_STATUS_INVALID,
                    Map.of("refundNo", String.valueOf(refundNo), "status", status.code(),
                            "target", RefundStatus.FAILED.code()));
        }
        this.status = RefundStatus.FAILED;
        this.remark = remark;
    }

    /**
     * 结果未知：1 处理中 → 5 结果未知（预占保持）。
     */
    public void markUnknown(String remark) {
        if (status != RefundStatus.PROCESSING) {
            throw new PayBusinessException(PayErrorCode.PAY_REFUND_STATUS_INVALID,
                    Map.of("refundNo", String.valueOf(refundNo), "status", status.code(),
                            "target", RefundStatus.UNKNOWN.code()));
        }
        this.status = RefundStatus.UNKNOWN;
        this.remark = remark;
    }

    public boolean isSuccess() {
        return status.isSuccess();
    }

    public Long getId() {
        return id;
    }

    public Long getTenantId() {
        return tenantId;
    }

    public String getRefundNo() {
        return refundNo;
    }

    public Long getTradeRefundOrderId() {
        return tradeRefundOrderId;
    }

    public String getTradeRefundNo() {
        return tradeRefundNo;
    }

    public Long getPaymentId() {
        return paymentId;
    }

    public String getPaymentNo() {
        return paymentNo;
    }

    public String getCurrency() {
        return currency;
    }

    public Long getRefundAmount() {
        return refundAmount;
    }

    public RefundStatus getStatus() {
        return status;
    }

    public LocalDateTime getSuccessAt() {
        return successAt;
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
