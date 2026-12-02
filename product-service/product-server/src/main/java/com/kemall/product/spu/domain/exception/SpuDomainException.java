package com.kemall.product.spu.domain.exception;

import com.kemall.common.contract.error.BusinessException;
import com.kemall.common.contract.error.ErrorCode;

import java.util.Map;

/**
 * SPU 子域异常基类。
 */
public class SpuDomainException extends BusinessException {

    private static final long serialVersionUID = 1L;

    public SpuDomainException(ErrorCode errorCode) {
        super(errorCode);
    }

    public SpuDomainException(ErrorCode errorCode, Map<String, Object> context) {
        super(errorCode, context);
    }
}
