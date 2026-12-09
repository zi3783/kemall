package com.kemall.inventory.stock.operation.domain.exception;

import com.kemall.common.contract.error.ErrorCode;

/**
 * 库存操作子域错误码（库存服务 44000 段：operation 4404x）。
 */
public enum OperationErrorCode implements ErrorCode {

    OPERATION_IDEMPOTENCY_CONFLICT(44041, "幂等键已被不同请求使用", 409),

    OPERATION_NOT_FOUND(44042, "操作记录不存在", 404),

    OPERATION_HASH_INVALID(44043, "请求哈希不合法", 400),

    OPERATION_TYPE_INVALID(44044, "操作类型不合法", 400),

    OPERATION_LOCK_TIMEOUT(44045, "操作繁忙，请重试", 409),
    ;

    private final Integer code;

    private final String message;

    private final int httpStatus;

    OperationErrorCode(Integer code, String message, int httpStatus) {
        this.code = code;
        this.message = message;
        this.httpStatus = httpStatus;
    }

    @Override
    public Integer getCode() {
        return code;
    }

    @Override
    public String getMessage() {
        return message;
    }

    @Override
    public int httpStatus() {
        return httpStatus;
    }
}
