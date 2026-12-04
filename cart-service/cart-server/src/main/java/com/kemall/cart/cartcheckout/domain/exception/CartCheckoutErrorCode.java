package com.kemall.cart.cartcheckout.domain.exception;

import com.kemall.common.contract.error.ErrorCode;

/**
 * 购物车结算子域错误码（购物车服务 43000 段：cartCheckout 4305x）。
 */
public enum CartCheckoutErrorCode implements ErrorCode {

    CHECKOUT_SCOPE_INVALID(43051, "结算作用域参数不完整", 400),

    CHECKOUT_NO_SELECTED_ITEMS(43052, "请先选择要结算的商品", 409),

    CHECKOUT_NO_VALID_ITEMS(43053, "选中的商品均不可结算", 409),
    ;

    private final Integer code;

    private final String message;

    private final int httpStatus;

    CartCheckoutErrorCode(Integer code, String message, int httpStatus) {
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
