package com.kemall.trade.ordergroup.domain.exception;

import com.kemall.common.contract.error.ErrorCode;

/**
 * 订单组子域错误码（trace-service 45000 段：ordergroup 4503x）。
 */
public enum OrderGroupErrorCode implements ErrorCode {

    GROUP_NOT_FOUND(45031, "订单组不存在", 404),

    GROUP_STATUS_INVALID(45032, "订单组状态不允许该操作", 409),

    GROUP_CANCEL_INELIGIBLE(45033, "订单组存在不可取消的子订单，整体取消被拒绝", 409),

    GROUP_CHILDREN_REQUIRED(45034, "订单组必须包含至少一个子订单", 400),

    GROUP_CONCURRENT_MODIFIED(45035, "订单组并发冲突，请重试", 409),

    GROUP_CANCEL_ALREADY_REQUESTED(45036, "订单组已存在取消申请", 409),

    GROUP_CANCEL_PARTIAL_FAILED(45037, "订单组取消部分子订单失败，已置部分取消", 409),

    GROUP_CHILD_SCOPE_MISMATCH(45038, "订单组内子订单租户归属不一致", 400),

    GROUP_CANCEL_EXECUTION_FAILED(45039, "订单组取消执行异常，待恢复", 500),
    ;

    private final Integer code;

    private final String message;

    private final int httpStatus;

    OrderGroupErrorCode(Integer code, String message, int httpStatus) {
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
