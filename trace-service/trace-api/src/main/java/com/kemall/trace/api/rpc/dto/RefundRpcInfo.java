package com.kemall.trace.api.rpc.dto;

import java.io.Serializable;

/**
 * 退款结果（Pay 契约占位 DTO）。
 */
public class RefundRpcInfo implements Serializable {

    private static final long serialVersionUID = 1L;

    /** Pay 服务退款单号 */
    private String refundNo;

    /** 关联支付单号 */
    private String paymentNo;

    /** 本次退款金额（分） */
    private Long refundAmount;

    /** 累计已退款金额（分） */
    private Long refundedAmount;

    /**
     * 退款状态：0处理中 1成功 2失败。
     * 处理中/未知结果必须以同一幂等键重放查询，禁止新建退款。
     */
    private Integer refundStatus;

    public String getRefundNo() {
        return refundNo;
    }

    public void setRefundNo(String refundNo) {
        this.refundNo = refundNo;
    }

    public String getPaymentNo() {
        return paymentNo;
    }

    public void setPaymentNo(String paymentNo) {
        this.paymentNo = paymentNo;
    }

    public Long getRefundAmount() {
        return refundAmount;
    }

    public void setRefundAmount(Long refundAmount) {
        this.refundAmount = refundAmount;
    }

    public Long getRefundedAmount() {
        return refundedAmount;
    }

    public void setRefundedAmount(Long refundedAmount) {
        this.refundedAmount = refundedAmount;
    }

    public Integer getRefundStatus() {
        return refundStatus;
    }

    public void setRefundStatus(Integer refundStatus) {
        this.refundStatus = refundStatus;
    }
}
