package com.kemall.pay.payment.domain.gateway;

import lombok.Data;

/**
 * 支付通道执行结果（Gateway DTO）。
 *
 * <p>{@code outcome} 三态：</p>
 * <ul>
 *   <li>{@code SUCCESS} — 通道明确成功，返回通道交易号；</li>
 *   <li>{@code FAILED} — 通道明确失败，返回错误码与信息；</li>
 *   <li>{@code UNKNOWN} — 通道结果未知（超时/网络抖动），后续须按 requestNo 查询确认。</li>
 * </ul>
 */
@Data
public class ProviderExecuteResult {

    public static final String OUTCOME_SUCCESS = "SUCCESS";
    public static final String OUTCOME_FAILED = "FAILED";
    public static final String OUTCOME_UNKNOWN = "UNKNOWN";

    /** 执行结果：SUCCESS / FAILED / UNKNOWN */
    private String outcome;

    /** 支付通道交易号（SUCCESS 时必填） */
    private String providerTransactionNo;

    /** 失败错误码（FAILED 时必填） */
    private String errorCode;

    /** 失败错误信息（FAILED 时必填） */
    private String errorMessage;

    /** 原始响应快照（JSON，落库留痕） */
    private String rawResponse;

    /** 通道账户引用（余额通道 = 账户 ID，退款入账目标凭据；各结果态均可携带） */
    private String providerAccountRef;

    public static ProviderExecuteResult success(String providerTransactionNo, String rawResponse) {
        ProviderExecuteResult r = new ProviderExecuteResult();
        r.setOutcome(OUTCOME_SUCCESS);
        r.setProviderTransactionNo(providerTransactionNo);
        r.setRawResponse(rawResponse);
        return r;
    }

    public static ProviderExecuteResult failed(String errorCode, String errorMessage, String rawResponse) {
        ProviderExecuteResult r = new ProviderExecuteResult();
        r.setOutcome(OUTCOME_FAILED);
        r.setErrorCode(errorCode);
        r.setErrorMessage(errorMessage);
        r.setRawResponse(rawResponse);
        return r;
    }

    public static ProviderExecuteResult unknown(String rawResponse) {
        ProviderExecuteResult r = new ProviderExecuteResult();
        r.setOutcome(OUTCOME_UNKNOWN);
        r.setRawResponse(rawResponse);
        return r;
    }

    public boolean isSuccess() {
        return OUTCOME_SUCCESS.equals(outcome);
    }

    public boolean isFailed() {
        return OUTCOME_FAILED.equals(outcome);
    }

    public boolean isUnknown() {
        return OUTCOME_UNKNOWN.equals(outcome);
    }
}
