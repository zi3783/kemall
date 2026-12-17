package com.kemall.pay.payment.domain.exception;

import com.kemall.common.contract.error.BusinessException;
import com.kemall.common.contract.error.ErrorCode;

import java.util.Map;

/**
 * 支付子域业务异常。
 */
public class PayBusinessException extends BusinessException {

    private static final long serialVersionUID = 1L;

    public PayBusinessException(ErrorCode errorCode) {
        super(errorCode);
    }

    public PayBusinessException(ErrorCode errorCode, Map<String, Object> context) {
        super(errorCode, context);
    }
}
