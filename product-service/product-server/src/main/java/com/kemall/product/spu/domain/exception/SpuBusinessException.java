package com.kemall.product.spu.domain.exception;

import com.kemall.common.contract.error.ErrorCode;

import java.util.Map;

/**
 * SPU 子域通用业务异常。
 */
public class SpuBusinessException extends SpuDomainException {

    private static final long serialVersionUID = 1L;

    public SpuBusinessException(ErrorCode errorCode) {
        super(errorCode);
    }

    public SpuBusinessException(ErrorCode errorCode, Map<String, Object> context) {
        super(errorCode, context);
    }
}
