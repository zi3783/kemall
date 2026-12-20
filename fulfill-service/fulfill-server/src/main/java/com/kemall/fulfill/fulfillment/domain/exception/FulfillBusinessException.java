package com.kemall.fulfill.fulfillment.domain.exception;

import com.kemall.common.contract.error.BusinessException;
import com.kemall.common.contract.error.ErrorCode;

import java.util.Map;

/**
 * 履约子域业务异常。
 */
public class FulfillBusinessException extends BusinessException {

    private static final long serialVersionUID = 1L;

    public FulfillBusinessException(ErrorCode errorCode) {
        super(errorCode);
    }

    public FulfillBusinessException(ErrorCode errorCode, Map<String, Object> context) {
        super(errorCode, context);
    }
}
