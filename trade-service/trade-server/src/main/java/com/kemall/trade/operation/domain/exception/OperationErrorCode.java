package com.kemall.trace.operation.domain.exception;

import com.kemall.common.contract.error.ErrorCode;

/**
 * 订单操作子域错误码（trace-service 45000 段：operation 4504x）。
 */
public enum OperationErrorCode implements ErrorCode {

    OPERATION_NOT_FOUND(45041, "订单操作记录不存在", 404),

    OPERATION_IDEMPOTENCY_CONFLICT(45042, "同一幂等键已绑定不同请求，禁止重放", 409),

    OPERATION_HASH_INVALID(45043, "操作请求规范化或哈希失败", 400),

    OPERATION_REJECTED_DUPLICATE(45044, "该幂等键对应的操作已被业务拒绝", 409),

    OPERATION_MANUAL_REQUIRED(45045, "该幂等键对应的操作需人工处理", 409),

    OPERATION_STATUS_INVALID(45046, "订单操作状态不允许该迁移", 409),

    OPERATION_RECOVERY_REQUIRED(45047, "该操作处于异常待恢复状态，请以同幂等键重试", 409),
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
