package com.kemall.inventory.reservation.domain.exception;

import com.kemall.common.contract.error.ErrorCode;

/**
 * 库存预占子域错误码（库存服务 44000 段：reservation 4406x）。
 */
public enum ReservationErrorCode implements ErrorCode {

    RESERVATION_NOT_FOUND(44061, "预占单不存在", 404),

    RESERVATION_AVAILABLE_INSUFFICIENT(44062, "可用库存不足，预占失败", 409),

    RESERVATION_STATUS_INVALID(44063, "预占状态不允许该操作", 409),

    RESERVATION_ORDER_DUPLICATE(44064, "该订单已存在预占", 409),

    RESERVATION_CONCURRENT_MODIFIED(44065, "预占并发冲突，请重试", 409),

    RESERVATION_LINES_TOO_LARGE(44066, "订单行数量或预占明细数量超过上限", 400),

    RESERVATION_QTY_INVALID(44067, "预占数量不合法", 400),

    RESERVATION_EXPIRE_INVALID(44068, "过期时间不合法", 400),

    RESERVATION_SHOP_REQUIRED(44069, "预占操作必须由店铺发起", 400),

    RESERVATION_REQUEST_INVALID(44070, "预占请求参数不合法", 400),

    COMPENSATION_STATUS_INVALID(44071, "预占状态不允许补偿入库（须为已扣减）", 409),

    COMPENSATION_QUANTITY_INVALID(44072, "补偿数量非法或超出预占明细数量", 400),

    COMPENSATION_FAILED(44073, "补偿入库失败，请重试", 500),
    ;

    private final Integer code;

    private final String message;

    private final int httpStatus;

    ReservationErrorCode(Integer code, String message, int httpStatus) {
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
