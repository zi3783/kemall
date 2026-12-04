package com.kemall.cart.cart.domain.exception;

import com.kemall.common.contract.error.BusinessException;

import java.util.Map;

/**
 * 购物车主域业务异常。
 */
public class CartBusinessException extends BusinessException {

    private static final long serialVersionUID = 1L;

    public CartBusinessException(CartErrorCode errorCode) {
        super(errorCode);
    }

    public CartBusinessException(CartErrorCode errorCode, Map<String, Object> context) {
        super(errorCode, context);
    }
}
