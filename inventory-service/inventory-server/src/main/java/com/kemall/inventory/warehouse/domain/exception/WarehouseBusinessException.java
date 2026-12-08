package com.kemall.inventory.warehouse.domain.exception;

import com.kemall.common.contract.error.BusinessException;
import com.kemall.common.contract.error.ErrorCode;

import java.util.Map;

/**
 * 仓库子域业务异常（仓库与绑定共用）。
 */
public class WarehouseBusinessException extends BusinessException {

    private static final long serialVersionUID = 1L;

    public WarehouseBusinessException(ErrorCode errorCode) {
        super(errorCode);
    }

    public WarehouseBusinessException(ErrorCode errorCode, Map<String, Object> context) {
        super(errorCode, context);
    }
}
