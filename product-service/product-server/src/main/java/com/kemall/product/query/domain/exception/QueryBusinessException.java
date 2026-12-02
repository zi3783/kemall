package com.kemall.product.query.domain.exception;

import com.kemall.common.contract.error.BusinessException;
import com.kemall.common.contract.error.ErrorCode;

import java.util.Map;

/**
 * 商品查询子域业务异常。
 */
public class QueryBusinessException extends BusinessException {

    private static final long serialVersionUID = 1L;

    public QueryBusinessException(ErrorCode errorCode) {
        super(errorCode);
    }

    public QueryBusinessException(ErrorCode errorCode, Map<String, Object> context) {
        super(errorCode, context);
    }
}
