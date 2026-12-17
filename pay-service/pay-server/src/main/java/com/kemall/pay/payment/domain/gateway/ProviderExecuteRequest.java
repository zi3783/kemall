package com.kemall.pay.payment.domain.gateway;

import lombok.Data;

/**
 * 支付通道执行请求（Gateway DTO）。
 *
 * <p>从 PaymentAttempt 聚合派生，传递给具体支付通道适配器。</p>
 */
@Data
public class ProviderExecuteRequest {

    /** 支付通道类型：STUB / ALIPAY / WECHAT_PAY / ... */
    private String providerType;

    /** Pay 生成的执行幂等号（通道按此去重） */
    private String requestNo;

    /** Pay 支付单号（通道流水关联） */
    private String paymentNo;

    /** 租户 ID */
    private Long tenantId;

    /** 执行金额（分） */
    private Long amount;

    /** 执行序号（attempt_no） */
    private Integer attemptNo;
}
