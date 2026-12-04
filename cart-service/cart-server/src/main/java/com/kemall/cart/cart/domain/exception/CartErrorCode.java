package com.kemall.cart.cart.domain.exception;

import com.kemall.common.contract.error.ErrorCode;

/**
 * 购物车主域错误码（购物车服务 43000 段：cart 子域 4301x）。
 */
public enum CartErrorCode implements ErrorCode {

    CART_SCOPE_INVALID(43011, "购物车作用域参数不合法", 400),

    CART_CURRENCY_INVALID(43012, "购物车币种不合法", 400),

    CART_STATUS_INVALID(43013, "购物车状态不合法", 400),

    CART_NOT_FOUND(43014, "购物车不存在", 404),

    CART_CONCURRENT_MODIFIED(43015, "购物车已被修改，请重试", 409),
    ;

    private final Integer code;

    private final String message;

    private final int httpStatus;

    CartErrorCode(Integer code, String message, int httpStatus) {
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
