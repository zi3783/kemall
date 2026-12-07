package com.kemall.cart.cartitem.domain.exception;

import com.kemall.common.contract.error.ErrorCode;

/**
 * 购物车明细子域错误码（购物车服务 43000 段：cartItem 4302x）。
 */
public enum CartItemErrorCode implements ErrorCode {

    CART_ITEM_NOT_FOUND(43021, "购物车明细不存在", 404),

    QUANTITY_INVALID(43022, "商品数量必须在 1-9999 之间", 400),

    BATCH_ADD_TOO_LARGE(43023, "批量加购单次不能超过 50 条", 400),

    BATCH_DELETE_TOO_LARGE(43024, "批量删除单次不能超过 100 条", 400),

    SKU_DUPLICATE_IN_REQUEST(43025, "批量加购中存在重复 SKU", 400),

    SELECTED_ALL_SCOPE_INVALID(43026, "没有可操作的购物车明细", 404),
    ;

    private final Integer code;

    private final String message;

    private final int httpStatus;

    CartItemErrorCode(Integer code, String message, int httpStatus) {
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
