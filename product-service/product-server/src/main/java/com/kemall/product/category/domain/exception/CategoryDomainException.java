package com.kemall.product.category.domain.exception;

import com.kemall.common.contract.error.BusinessException;
import com.kemall.common.contract.error.ErrorCode;

import java.util.Map;

/**
 * 分类子域异常基类。
 */
public class CategoryDomainException extends BusinessException {

    private static final long serialVersionUID = 1L;

    public CategoryDomainException(ErrorCode errorCode) {
        super(errorCode);
    }

    public CategoryDomainException(ErrorCode errorCode, Map<String, Object> context) {
        super(errorCode, context);
    }
}
