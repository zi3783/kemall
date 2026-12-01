package com.kemall.product.attribute.domain.exception;

import com.kemall.common.contract.error.BusinessException;
import com.kemall.common.contract.error.ErrorCode;

import java.util.Map;

/**
 * 属性子域异常基类。
 */
public class AttributeDomainException extends BusinessException {

    private static final long serialVersionUID = 1L;

    public AttributeDomainException(ErrorCode errorCode) {
        super(errorCode);
    }

    public AttributeDomainException(ErrorCode errorCode, Map<String, Object> context) {
        super(errorCode, context);
    }
}
