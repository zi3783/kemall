package com.kemall.pay.payment.domain.model;

import com.kemall.pay.payment.domain.exception.PayBusinessException;
import com.kemall.pay.payment.domain.exception.PayErrorCode;

import java.util.Map;

/**
 * 支付执行尝试状态（pay_db.payment_attempt.status）。
 */
public enum AttemptStatus {

    /** 待执行 */
    PENDING(0),

    /** 处理中 */
    PROCESSING(1),

    /** 成功 */
    SUCCESS(2),

    /** 明确失败 */
    FAILED(3),

    /** 结果未知（超时等，需同 request_no 查询重试） */
    UNKNOWN(4),
    ;

    private final int code;

    AttemptStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public static AttemptStatus fromCode(Integer code) {
        if (code == null) {
            throw new PayBusinessException(PayErrorCode.PAY_STATUS_INVALID);
        }
        for (AttemptStatus status : values()) {
            if (status.code == code) {
                return status;
            }
        }
        throw new PayBusinessException(PayErrorCode.PAY_STATUS_INVALID, Map.of("code", code));
    }
}
