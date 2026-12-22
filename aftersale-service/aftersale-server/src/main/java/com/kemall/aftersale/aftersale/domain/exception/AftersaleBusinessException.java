package com.kemall.aftersale.aftersale.domain.exception;

import com.kemall.common.contract.error.BusinessException;
import com.kemall.common.contract.error.ErrorCode;

import java.util.Map;

/**
 * 售后子域业务异常。
 */
public class AftersaleBusinessException extends BusinessException {

    private static final long serialVersionUID = 1L;

    public AftersaleBusinessException(ErrorCode errorCode) {
        super(errorCode);
    }

    public AftersaleBusinessException(ErrorCode errorCode, Map<String, Object> context) {
        super(errorCode, context);
    }
}
