package com.kemall.pay.api.rpc.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 创建支付单请求。
 *
 * <p>金额单位为分（BIGINT），币种 ISO 4217 CHAR(3)，与 trade_db 金额口径一致。</p>
 */
@Data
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
}
