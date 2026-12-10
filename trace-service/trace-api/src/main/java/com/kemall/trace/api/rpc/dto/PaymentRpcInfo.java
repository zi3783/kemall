package com.kemall.trace.api.rpc.dto;

import java.io.Serializable;

/**
 * 支付单信息（Pay 契约占位 DTO）。
 *
 * <p>{@code paymentStatus} 语义与 trade_db.order_payment_record.payment_status
 * 对齐：0待支付 1支付中 2成功 3关闭 4失败 5退款中 6部分退款 7已退款。
 * Pay 服务建成后由 pay-api 的正式枚举替换。</p>
 */
public class PaymentRpcInfo implements Serializable {

    private static final long serialVersionUID = 1L;

    /** Pay 服务支付单号 */
    private String paymentNo;

    /** 关联子订单号 */
    private String orderNo;

    /** 应收金额（分） */
    private Long paymentAmount;

    /** 已支付金额（分） */
    private Long paidAmount;

    /** 已退款金额（分） */
    private Long refundedAmount;

    /** 支付状态：0待支付 1支付中 2成功 3关闭 4失败 5退款中 6部分退款 7已退款 */
    private Integer paymentStatus;

    /** 支付成功时间（epoch millis），未支付为 null */
    private Long paidAtMillis;

    public String getPaymentNo() {
        return paymentNo;
    }

    public void setPaymentNo(String paymentNo) {
        this.paymentNo = paymentNo;
    }

    public String getOrderNo() {
        return orderNo;
    }

    public void setOrderNo(String orderNo) {
        this.orderNo = orderNo;
    }

    public Long getPaymentAmount() {
        return paymentAmount;
    }

    public void setPaymentAmount(Long paymentAmount) {
        this.paymentAmount = paymentAmount;
    }

    public Long getPaidAmount() {
        return paidAmount;
    }

    public void setPaidAmount(Long paidAmount) {
        this.paidAmount = paidAmount;
    }

    public Long getRefundedAmount() {
        return refundedAmount;
    }

    public void setRefundedAmount(Long refundedAmount) {
        this.refundedAmount = refundedAmount;
    }

    public Integer getPaymentStatus() {
        return paymentStatus;
    }

    public void setPaymentStatus(Integer paymentStatus) {
        this.paymentStatus = paymentStatus;
    }

    public Long getPaidAtMillis() {
        return paidAtMillis;
    }

    public void setPaidAtMillis(Long paidAtMillis) {
        this.paidAtMillis = paidAtMillis;
    }
}
