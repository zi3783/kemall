package com.kemall.inventory.warehouse.domain.exception;

import com.kemall.common.contract.error.ErrorCode;

/**
 * 仓库子域错误码（库存服务 44000 段：warehouse 4401x）。
 */
public enum WarehouseErrorCode implements ErrorCode {

    WAREHOUSE_TYPE_INVALID(44011, "仓库类型不合法", 400),

    WAREHOUSE_STATUS_INVALID(44012, "仓库状态不合法", 400),

    WAREHOUSE_NOT_FOUND(44013, "仓库不存在", 404),

    WAREHOUSE_CODE_DUPLICATE(44014, "仓库编码已存在", 409),

    WAREHOUSE_ADDRESS_INVALID(44015, "仓库地址不是合法 JSON", 400),
    ;

    private final Integer code;

    private final String message;

    private final int httpStatus;

    WarehouseErrorCode(Integer code, String message, int httpStatus) {
        this.code = code;
        this.message = message;
        this.httpStatus = httpStatus;
    }

    @Override
    public Integer getCode() {
        return code;
    }

    @Override
    public String getMessage() {
        return message;
    }

    @Override
    public int httpStatus() {
        return httpStatus;
    }
}
