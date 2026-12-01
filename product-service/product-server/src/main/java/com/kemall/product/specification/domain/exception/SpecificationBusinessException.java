package com.kemall.product.specification.domain.exception;

import com.kemall.common.contract.error.ErrorCode;

import java.util.Map;

/**
 * 规格子域通用业务异常。
 */
public class SpecificationBusinessException extends SpecificationDomainException {

    private static final long serialVersionUID = 1L;

    public SpecificationBusinessException(ErrorCode errorCode) {
        super(errorCode);
    }

    public SpecificationBusinessException(ErrorCode errorCode, Map<String, Object> context) {
        super(errorCode, context);
    }
}
