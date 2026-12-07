package com.kemall.cart.cartitem.domain.exception;

import com.kemall.common.contract.error.BusinessException;

import java.util.Map;

/**
 * 购物车明细子域业务异常。
 */
public class CartItemBusinessException extends BusinessException {

    private static final long serialVersionUID = 1L;

    public CartItemBusinessException(CartItemErrorCode errorCode) {
        super(errorCode);
    }

    public CartItemBusinessException(CartItemErrorCode errorCode, Map<String, Object> context) {
        super(errorCode, context);
    }
}
