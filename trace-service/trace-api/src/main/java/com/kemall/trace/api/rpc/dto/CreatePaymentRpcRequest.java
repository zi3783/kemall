package com.kemall.trace.api.rpc.dto;

import java.io.Serializable;

/**
 * 创建支付单请求（Pay 契约占位 DTO）。
 *
 * <p>金额单位为分（BIGINT），币种 ISO 4217 CHAR(3)，与 trade_db 金额口径一致。</p>
 */
public class CreatePaymentRpcRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long tenantId;

    private Long shopId;

    /** 子订单 ID（trade_order.id） */
    private Long orderId;

    /** 子订单号（trade_order.order_no） */
    private String orderNo;

    /** 本次应收金额（分） */
    private Long paymentAmount;

    /** 币种 ISO 4217 */
    private String currency;

    /** 支付截止时间（epoch millis），Pay 侧据此控制支付通道有效期 */
    private Long paymentDeadlineMillis;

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

    public String getCurrency() {
        return currency;
    }

    public void setCurrency(String currency) {
        this.currency = currency;
    }

    public Long getPaymentDeadlineMillis() {
        return paymentDeadlineMillis;
    }

    public void setPaymentDeadlineMillis(Long paymentDeadlineMillis) {
        this.paymentDeadlineMillis = paymentDeadlineMillis;
    }
}
