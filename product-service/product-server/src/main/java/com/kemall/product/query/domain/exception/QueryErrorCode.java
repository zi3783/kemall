package com.kemall.product.query.domain.exception;

import com.kemall.common.contract.error.ErrorCode;

/**
 * 商品查询子域错误码（商品服务 30000 段：查询 3030x）。
 */
public enum QueryErrorCode implements ErrorCode {

    SORT_FIELD_INVALID(30301, "排序字段或方向不合法", 400),

    TIME_RANGE_INVALID(30302, "时间区间不合法，开始时间不能晚于结束时间", 400),

    QUERY_PARAM_INVALID(30303, "查询参数不合法", 400),

    PLATFORM_SCOPE_REQUIRED(30304, "必须在平台工作空间执行该查询", 403),
    ;

    private final Integer code;

    private final String message;

    private final int httpStatus;

    QueryErrorCode(Integer code, String message, int httpStatus) {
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
