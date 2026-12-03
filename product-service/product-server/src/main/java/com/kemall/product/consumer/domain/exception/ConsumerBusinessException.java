package com.kemall.product.consumer.domain.exception;

import com.kemall.common.contract.error.BusinessException;

import java.util.Map;

/**
 * 消费者商品查询业务异常。
 */
public class ConsumerBusinessException extends BusinessException {

    private static final long serialVersionUID = 1L;

    public ConsumerBusinessException(ConsumerErrorCode errorCode) {
        super(errorCode);
    }

    public ConsumerBusinessException(ConsumerErrorCode errorCode, Map<String, Object> context) {
        super(errorCode, context);
    }
}
