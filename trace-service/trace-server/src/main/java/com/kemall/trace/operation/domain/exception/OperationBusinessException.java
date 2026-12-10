package com.kemall.trace.operation.domain.exception;

import com.kemall.common.contract.error.BusinessException;
import com.kemall.common.contract.error.ErrorCode;

import java.util.Map;

/**
 * 订单操作子域业务异常。
 */
public class OperationBusinessException extends BusinessException {

    private static final long serialVersionUID = 1L;

    public OperationBusinessException(ErrorCode errorCode) {
        super(errorCode);
    }

    public OperationBusinessException(ErrorCode errorCode, Map<String, Object> context) {
        super(errorCode, context);
    }
}
