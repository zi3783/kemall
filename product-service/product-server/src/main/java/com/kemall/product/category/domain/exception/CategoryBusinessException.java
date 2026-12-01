package com.kemall.product.category.domain.exception;

import com.kemall.common.contract.error.ErrorCode;

import java.util.Map;

/**
 * 分类子域通用业务异常（参数非法、越权、冲突、状态不允许）。
 */
public class CategoryBusinessException extends CategoryDomainException {

    private static final long serialVersionUID = 1L;

    public CategoryBusinessException(ErrorCode errorCode) {
        super(errorCode);
    }

    public CategoryBusinessException(ErrorCode errorCode, Map<String, Object> context) {
        super(errorCode, context);
    }
}
