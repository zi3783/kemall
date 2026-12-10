package com.kemall.trace.api.rpc.dto;

import java.io.Serializable;

/**
 * 退款请求（Pay 契约占位 DTO）。
 *
 * <p>已支付取消流程约束：退款金额 = 剩余实际已支付金额，全额退；
 * 退款成功后由 Trade 发起独立的库存入库补偿，禁止释放已扣减的预占。</p>
 */
public class RefundRpcRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long tenantId;

    private Long shopId;

    /** 子订单 ID（trade_order.id） */
    private Long orderId;

    /** Pay 服务支付单号 */
    private String paymentNo;

    /** 本次退款金额（分） */
    private Long refundAmount;

    /** 币种 ISO 4217 */
    private String currency;

    /** 退款原因 */
    private String reason;

    public Long getTenantId() {
        return tenantId;
    }

    public void setTenantId(Long tenantId) {
        this.tenantId = tenantId;
    }

    public Long getShopId() {
        return shopId;
    }

    public void setShopId(Long shopId) {
        this.shopId = shopId;
    }

    public Long getOrderId() {
        return orderId;
    }

    public void setOrderId(Long orderId) {
        this.orderId = orderId;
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

    public String getCurrency() {
        return currency;
    }

    public void setCurrency(String currency) {
        this.currency = currency;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}
