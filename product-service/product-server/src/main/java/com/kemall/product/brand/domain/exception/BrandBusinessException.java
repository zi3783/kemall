package com.kemall.product.brand.domain.exception;

import com.kemall.common.contract.error.ErrorCode;

import java.util.Map;

/**
 * 品牌子域通用业务异常。
 */
public class BrandBusinessException extends BrandDomainException {

    private static final long serialVersionUID = 1L;

    public BrandBusinessException(ErrorCode errorCode) {
        super(errorCode);
    }

    public BrandBusinessException(ErrorCode errorCode, Map<String, Object> context) {
        super(errorCode, context);
    }
}
