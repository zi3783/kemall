package com.kemall.pay.payment.domain.gateway;

import lombok.Data;

/**
 * 退款通道执行请求（Gateway DTO）。
 */
@Data
public class ProviderRefundRequest {

    /** 支付通道类型：STUB / ALIPAY / WECHAT_PAY / ... */
    private String providerType;

    /** Pay 生成的退款执行幂等号（通道按此去重） */
    private String requestNo;

    /** Pay 退款单号 */
    private String refundNo;

    /** 原 Pay 支付单号 */
    private String paymentNo;

    private Long tenantId;

    /** 退款金额（分） */
    private Long amount;

    /** 执行序号（attempt_no） */
    private Integer attemptNo;

    /** 币种 */
    private String currency;
}
