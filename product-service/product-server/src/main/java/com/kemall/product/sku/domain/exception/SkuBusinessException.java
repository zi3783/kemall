package com.kemall.product.sku.domain.exception;

import com.kemall.common.contract.error.ErrorCode;

import java.util.Map;

/**
 * SKU 子域通用业务异常。
 */
public class SkuBusinessException extends SkuDomainException {

    private static final long serialVersionUID = 1L;

    public SkuBusinessException(ErrorCode errorCode) {
        super(errorCode);
    }

    public SkuBusinessException(ErrorCode errorCode, Map<String, Object> context) {
        super(errorCode, context);
    }
}
