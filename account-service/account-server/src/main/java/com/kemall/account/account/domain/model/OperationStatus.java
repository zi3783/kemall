package com.kemall.account.account.domain.model;

import com.kemall.account.account.domain.exception.AccountBusinessException;
import com.kemall.account.account.domain.exception.AccountErrorCode;

import java.util.Map;

/**
 * 资金操作状态（account_operation.status）。
 *
 * <pre>
 * 0 PROCESSING 处理中：幂等占位已提交，业务事务尚未完成（崩溃遗留可接管重试）
 * 1 SUCCESS    成功：结果快照已落库，同键同参重放直接返回该结果
 * 2 FAILED     明确失败：可换幂等键重试（同键同参重试不再执行）
 * </pre>
 */
public enum OperationStatus {

    /** 处理中 */
    PROCESSING(0),

    /** 成功 */
    SUCCESS(1),

    /** 明确失败 */
    FAILED(2),
    ;

    private final int code;

    OperationStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public boolean isProcessing() {
        return this == PROCESSING;
    }

    public boolean isSuccess() {
        return this == SUCCESS;
    }

    /**
     * 是否已出结论（成功或明确失败）：出结论后不得回退为处理中。
     */
    public boolean isFinal() {
        return this == SUCCESS || this == FAILED;
    }

    public static OperationStatus fromCode(Integer code) {
        if (code != null) {
            for (OperationStatus status : values()) {
                if (status.code == code) {
                    return status;
                }
            }
        }
        throw new AccountBusinessException(AccountErrorCode.OPERATION_STATUS_INVALID,
                Map.of("operationStatus", String.valueOf(code)));
    }
}
