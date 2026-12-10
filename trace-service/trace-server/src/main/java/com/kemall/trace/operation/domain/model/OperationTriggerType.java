package com.kemall.trace.operation.domain.model;

import com.kemall.trace.operation.domain.exception.OperationBusinessException;
import com.kemall.trace.operation.domain.exception.OperationErrorCode;

import java.util.Map;

/**
 * 操作触发来源（order_operation.trigger_type）。
 */
public enum OperationTriggerType {

    /** 用户主动操作 */
    USER(1),

    /** 商家操作 */
    MERCHANT(2),

    /** 系统超时 */
    SYSTEM_TIMEOUT(3),

    /** 平台操作 */
    PLATFORM(4),
    ;

    private final int code;

    OperationTriggerType(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public boolean isSystem() {
        return this == SYSTEM_TIMEOUT;
    }

    public static OperationTriggerType fromCode(Integer code) {
        if (code == null) {
            throw new OperationBusinessException(OperationErrorCode.OPERATION_STATUS_INVALID);
        }
        for (OperationTriggerType type : values()) {
            if (type.code == code) {
                return type;
            }
        }
        throw new OperationBusinessException(OperationErrorCode.OPERATION_STATUS_INVALID,
                Map.of("code", code));
    }
}
