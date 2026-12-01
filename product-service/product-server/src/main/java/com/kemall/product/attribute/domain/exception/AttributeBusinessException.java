package com.kemall.product.attribute.domain.exception;

import com.kemall.common.contract.error.ErrorCode;

import java.util.Map;

/**
 * 属性子域通用业务异常。
 */
public class AttributeBusinessException extends AttributeDomainException {

    private static final long serialVersionUID = 1L;

    public AttributeBusinessException(ErrorCode errorCode) {
        super(errorCode);
    }

    public AttributeBusinessException(ErrorCode errorCode, Map<String, Object> context) {
        super(errorCode, context);
    }
}
