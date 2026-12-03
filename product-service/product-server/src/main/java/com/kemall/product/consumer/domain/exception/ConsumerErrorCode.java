package com.kemall.product.consumer.domain.exception;

import com.kemall.common.contract.error.ErrorCode;

/**
 * 消费者商品查询错误码（商品服务 30000 段：消费者查询 3040x）。
 */
public enum ConsumerErrorCode implements ErrorCode {

    CONSUMER_PRODUCT_NOT_FOUND(30401, "商品不存在或已下架", 404),

    CONSUMER_QUERY_INVALID(30402, "消费者查询参数不合法", 400),
    ;

    private final Integer code;

    private final String message;

    private final int httpStatus;

    ConsumerErrorCode(Integer code, String message, int httpStatus) {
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
