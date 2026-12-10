package com.kemall.trace.order.domain.exception;

import com.kemall.common.contract.error.BusinessException;
import com.kemall.common.contract.error.ErrorCode;

import java.util.Map;

/**
 * 订单子域业务异常。
 */
public class OrderBusinessException extends BusinessException {

    private static final long serialVersionUID = 1L;

    public OrderBusinessException(ErrorCode errorCode) {
        super(errorCode);
    }

    public OrderBusinessException(ErrorCode errorCode, Map<String, Object> context) {
        super(errorCode, context);
    }
}
