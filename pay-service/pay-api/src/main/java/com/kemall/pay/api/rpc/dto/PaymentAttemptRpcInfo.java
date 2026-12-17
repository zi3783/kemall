package com.kemall.pay.api.rpc.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 支付执行尝试信息（RPC 返回）。
 *
 * <p>{@code attemptStatus} 为 Pay 侧字典（pay_db.payment_attempt.status）：
 * 0待执行 1处理中 2成功 3明确失败 4结果未知。</p>
 */
@Data
public class PaymentAttemptRpcInfo implements Serializable {

    private static final long serialVersionUID = 1L;

    /** Pay 服务支付单号 */
    private String paymentNo;

    /** 本支付单内执行序号，从 1 开始 */
    private Integer attemptNo;

    /** 支付通道类型 */
    private String providerType;

    /** 执行幂等号（request_no，重试保持不变，执行方按此去重） */
    private String requestNo;

    /** 支付通道交易号（成功后回填） */
    private String providerTransactionNo;

    /** 本 attempt 金额（分） */
    private Long amount;

    /** 执行状态：0待执行 1处理中 2成功 3明确失败 4结果未知 */
    private Integer attemptStatus;

    /** 关联的 payment 当前状态 */
    private Integer paymentStatus;

    /** 执行成功时间（epoch millis），未结束为 null */
    private Long finishedAtMillis;

    /** 失败错误码（明确失败时回填） */
    private String errorCode;

    /** 失败错误信息（明确失败时回填） */
    private String errorMessage;
}
