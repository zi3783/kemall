package com.kemall.trace.ordergroup.domain.exception;

import com.kemall.common.contract.error.BusinessException;
import com.kemall.common.contract.error.ErrorCode;

import java.util.Map;

/**
 * 订单组子域业务异常。
 */
public class OrderGroupBusinessException extends BusinessException {

    private static final long serialVersionUID = 1L;

    public OrderGroupBusinessException(ErrorCode errorCode) {
        super(errorCode);
    }

    public OrderGroupBusinessException(ErrorCode errorCode, Map<String, Object> context) {
        super(errorCode, context);
    }
}
