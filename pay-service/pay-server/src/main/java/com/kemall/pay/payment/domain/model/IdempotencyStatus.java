package com.kemall.pay.payment.domain.model;

import com.kemall.pay.payment.domain.exception.PayBusinessException;
import com.kemall.pay.payment.domain.exception.PayErrorCode;

import java.util.Map;

/**
 * 幂等记录状态（pay_db.idempotency_record.status）。
 */
public enum IdempotencyStatus {

    /** 处理中 */
    PROCESSING(0),

    /** 成功（response_json 可重放） */
    SUCCESS(1),

    /** 最终失败 */
    FINAL_FAILURE(2),
    ;

    private final int code;

    IdempotencyStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public static IdempotencyStatus fromCode(Integer code) {
        if (code == null) {
            throw new PayBusinessException(PayErrorCode.PAY_STATUS_INVALID);
        }
        for (IdempotencyStatus status : values()) {
            if (status.code == code) {
                return status;
            }
        }
        throw new PayBusinessException(PayErrorCode.PAY_STATUS_INVALID, Map.of("code", code));
    }
}
