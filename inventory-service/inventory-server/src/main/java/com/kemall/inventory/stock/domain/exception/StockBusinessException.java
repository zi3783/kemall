package com.kemall.inventory.stock.domain.exception;

import com.kemall.common.contract.error.BusinessException;
import com.kemall.common.contract.error.ErrorCode;

import java.util.Map;

/**
 * 库存子域业务异常。
 */
public class StockBusinessException extends BusinessException {

    private static final long serialVersionUID = 1L;

    public StockBusinessException(ErrorCode errorCode) {
        super(errorCode);
    }

    public StockBusinessException(ErrorCode errorCode, Map<String, Object> context) {
        super(errorCode, context);
    }
}
