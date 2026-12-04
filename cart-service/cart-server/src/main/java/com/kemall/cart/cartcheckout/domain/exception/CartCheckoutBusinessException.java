package com.kemall.cart.cartcheckout.domain.exception;

import com.kemall.common.contract.error.BusinessException;

/**
 * 购物车结算子域业务异常。
 */
public class CartCheckoutBusinessException extends BusinessException {

    private static final long serialVersionUID = 1L;

    public CartCheckoutBusinessException(CartCheckoutErrorCode errorCode) {
        super(errorCode);
    }
}
