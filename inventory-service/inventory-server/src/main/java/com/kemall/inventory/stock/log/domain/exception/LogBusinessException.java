package com.kemall.inventory.stock.log.domain.exception;

import com.kemall.common.contract.error.BusinessException;
import com.kemall.common.contract.error.ErrorCode;

import java.util.Map;

/**
 * 库存流水子域业务异常。
 */
public class LogBusinessException extends BusinessException {

    private static final long serialVersionUID = 1L;

    public LogBusinessException(ErrorCode errorCode) {
        super(errorCode);
    }

    public LogBusinessException(ErrorCode errorCode, Map<String, Object> context) {
        super(errorCode, context);
    }
}
