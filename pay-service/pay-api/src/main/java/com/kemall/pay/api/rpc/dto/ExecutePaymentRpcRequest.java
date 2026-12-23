package com.kemall.pay.api.rpc.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 发起支付执行 RPC 请求。
 *
 * <p>用于交易服务在 C 端用户点击「立即支付」后，驱动 Pay 服务从「待执行/处理中」的 attempt
 * 向支付通道发起执行。桩实现下会按配置返回 SUCCESS/FAILED/UNKNOWN。</p>
 */
@Data
public class ExecutePaymentRpcRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /** Pay 服务支付单号 */
    private String paymentNo;

    /** 要执行的 attempt 序号（可空；空时取「待执行/处理中」的 attempt） */
    private Integer attemptNo;

    /** 支付通道类型（余额支付填 ACCOUNT，桩实现填 STUB） */
    private String providerType;

    /** 支付方式（余额支付填 BALANCE；落 payment.payment_method，缺省取 providerType） */
    private String paymentMethod;
}
