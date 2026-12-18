package com.kemall.pay.payment.domain.gateway;

import lombok.Data;

/**
 * 退款通道执行结果（Gateway DTO）。
 *
 * <p>{@code outcome} 三态与支付执行一致：SUCCESS / FAILED / UNKNOWN。</p>
 */
@Data
public class ProviderRefundResult {

    public static final String OUTCOME_SUCCESS = "SUCCESS";
    public static final String OUTCOME_FAILED = "FAILED";
    public static final String OUTCOME_UNKNOWN = "UNKNOWN";

    private String outcome;

    /** 通道退款流水号（SUCCESS 时必填） */
    private String providerTransactionNo;

    private String errorCode;

    private String errorMessage;

    /** 原始响应快照（JSON，落库留痕） */
    private String rawResponse;

    public static ProviderRefundResult success(String providerTransactionNo, String rawResponse) {
        ProviderRefundResult r = new ProviderRefundResult();
        r.setOutcome(OUTCOME_SUCCESS);
        r.setProviderTransactionNo(providerTransactionNo);
        r.setRawResponse(rawResponse);
        return r;
    }

    public static ProviderRefundResult failed(String errorCode, String errorMessage, String rawResponse) {
        ProviderRefundResult r = new ProviderRefundResult();
        r.setOutcome(OUTCOME_FAILED);
        r.setErrorCode(errorCode);
        r.setErrorMessage(errorMessage);
        r.setRawResponse(rawResponse);
        return r;
    }

    public static ProviderRefundResult unknown(String rawResponse) {
        ProviderRefundResult r = new ProviderRefundResult();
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
}
