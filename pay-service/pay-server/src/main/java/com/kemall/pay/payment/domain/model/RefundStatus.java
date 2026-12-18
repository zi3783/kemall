package com.kemall.pay.payment.domain.model;

import com.kemall.pay.payment.domain.exception.PayBusinessException;
import com.kemall.pay.payment.domain.exception.PayErrorCode;

import java.util.Map;

/**
 * 退款单状态（pay_db.refund.status）。
 */
public enum RefundStatus {

    /** 待退款 */
    PENDING(0),

    /** 处理中（已向执行方发起退款） */
    PROCESSING(1),

    /** 退款成功 */
    SUCCESS(2),

    /** 明确失败（退款金额预占已释放） */
    FAILED(3),

    /** 已关闭 */
    CLOSED(4),

    /** 结果未知（预占保持，须同 request_no 查询确认） */
    UNKNOWN(5),
    ;

    private final int code;

    RefundStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public boolean isSuccess() {
        return this == SUCCESS;
    }

    /**
     * 终态：成功 / 明确失败 / 已关闭。结果未知仍需继续查询确认。
     */
    public boolean isFinal() {
        return this == SUCCESS || this == FAILED || this == CLOSED;
    }

    /**
     * 可继续执行：待退款 / 处理中 / 结果未知。
     */
    public boolean isResumable() {
        return this == PENDING || this == PROCESSING || this == UNKNOWN;
    }

    public static RefundStatus fromCode(Integer code) {
        if (code == null) {
            throw new PayBusinessException(PayErrorCode.PAY_STATUS_INVALID);
        }
        for (RefundStatus status : values()) {
            if (status.code == code) {
                return status;
            }
        }
        throw new PayBusinessException(PayErrorCode.PAY_STATUS_INVALID, Map.of("refundCode", code));
    }
}
