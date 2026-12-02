package com.kemall.product.media.domain.exception;

import com.kemall.common.contract.error.BusinessException;
import com.kemall.common.contract.error.ErrorCode;

import java.util.Map;

/**
 * 媒体子域异常基类。
 */
public class MediaDomainException extends BusinessException {

    private static final long serialVersionUID = 1L;

    public MediaDomainException(ErrorCode errorCode) {
        super(errorCode);
    }

    public MediaDomainException(ErrorCode errorCode, Map<String, Object> context) {
        super(errorCode, context);
    }
}
