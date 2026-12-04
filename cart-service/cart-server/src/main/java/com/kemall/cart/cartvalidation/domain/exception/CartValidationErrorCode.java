package com.kemall.cart.cartvalidation.domain.exception;

import com.kemall.common.contract.error.ErrorCode;

/**
 * 购物车校验子域错误码（购物车服务 43000 段：cartValidation 4304x）。
 */
public enum CartValidationErrorCode implements ErrorCode {

    VALIDATION_ITEMS_EMPTY(43041, "待校验购物车商品不能为空", 400),

    PRODUCT_RPC_UNAVAILABLE(43042, "商品服务暂不可用，请稍后重试", 503),

    PRODUCT_BATCH_TOO_LARGE(43043, "商品批量查询数量超限", 400),
    ;

    private final Integer code;

    private final String message;

    private final int httpStatus;

    CartValidationErrorCode(Integer code, String message, int httpStatus) {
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
