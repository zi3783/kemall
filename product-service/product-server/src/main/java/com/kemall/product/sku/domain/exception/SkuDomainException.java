package com.kemall.product.sku.domain.exception;

import com.kemall.common.contract.error.BusinessException;
import com.kemall.common.contract.error.ErrorCode;

import java.util.Map;

/**
 * SKU 子域异常基类。
 */
public class SkuDomainException extends BusinessException {

    private static final long serialVersionUID = 1L;

    public SkuDomainException(ErrorCode errorCode) {
        super(errorCode);
    }

    public SkuDomainException(ErrorCode errorCode, Map<String, Object> context) {
        super(errorCode, context);
    }
}
