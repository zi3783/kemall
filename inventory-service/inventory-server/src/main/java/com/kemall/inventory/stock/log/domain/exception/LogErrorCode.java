package com.kemall.inventory.stock.log.domain.exception;

import com.kemall.common.contract.error.ErrorCode;

/**
 * 库存流水子域错误码（库存服务 44000 段：log 4405x）。
 */
public enum LogErrorCode implements ErrorCode {

    LOG_NOT_FOUND(44051, "流水不存在", 404),

    LOG_BATCH_TOO_LARGE(44052, "流水批量数量超过上限", 400),

    LOG_QUERY_INVALID(44053, "流水查询条件不合法", 400),
    ;

    private final Integer code;

    private final String message;

    private final int httpStatus;

    LogErrorCode(Integer code, String message, int httpStatus) {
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
