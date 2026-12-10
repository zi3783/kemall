package com.kemall.trace.operation.domain.model;

import com.kemall.trace.operation.domain.exception.OperationBusinessException;
import com.kemall.trace.operation.domain.exception.OperationErrorCode;

import java.util.Map;

/**
 * 订单操作状态（order_operation.operation_status）。
 */
public enum OperationStatus {

    /** 处理中 */
    PROCESSING(0),

    /** 成功（终态，重放时返回既有结果） */
    SUCCESS(1),

    /** 业务拒绝（终态，重放时原样拒绝） */
    BUSINESS_REJECTED(2),

    /** 可重试失败（非终态，重试继续执行） */
    RETRYABLE_FAILURE(3),

    /** 需人工处理（终态，重放时提示人工介入） */
    MANUAL_REQUIRED(4),
    ;

    private final int code;

    OperationStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    /**
     * 可继续执行/重试：0 处理中 / 3 可重试失败。
     */
    public boolean isRetryable() {
        return this == PROCESSING || this == RETRYABLE_FAILURE;
    }

    /**
     * 终态：1 / 2 / 4（结果确定，重放不再执行）。
     */
    public boolean isFinal() {
        return this == SUCCESS || this == BUSINESS_REJECTED || this == MANUAL_REQUIRED;
    }

    public static OperationStatus fromCode(Integer code) {
        if (code == null) {
            throw new OperationBusinessException(OperationErrorCode.OPERATION_STATUS_INVALID);
        }
        for (OperationStatus status : values()) {
            if (status.code == code) {
                return status;
            }
        }
        throw new OperationBusinessException(OperationErrorCode.OPERATION_STATUS_INVALID,
                Map.of("code", code));
    }
}
