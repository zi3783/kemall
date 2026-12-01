package com.kemall.product.specification.domain.exception;

import com.kemall.common.contract.error.BusinessException;
import com.kemall.common.contract.error.ErrorCode;

import java.util.Map;

/**
 * 规格子域异常基类。
 */
public class SpecificationDomainException extends BusinessException {

    private static final long serialVersionUID = 1L;

    public SpecificationDomainException(ErrorCode errorCode) {
        super(errorCode);
    }

    public SpecificationDomainException(ErrorCode errorCode, Map<String, Object> context) {
        super(errorCode, context);
    }
}
