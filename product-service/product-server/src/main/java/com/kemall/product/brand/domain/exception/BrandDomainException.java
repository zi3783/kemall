package com.kemall.product.brand.domain.exception;

import com.kemall.common.contract.error.BusinessException;
import com.kemall.common.contract.error.ErrorCode;

import java.util.Map;

/**
 * 品牌子域异常基类。
 */
public class BrandDomainException extends BusinessException {

    private static final long serialVersionUID = 1L;

    public BrandDomainException(ErrorCode errorCode) {
        super(errorCode);
    }

    public BrandDomainException(ErrorCode errorCode, Map<String, Object> context) {
        super(errorCode, context);
    }
}
