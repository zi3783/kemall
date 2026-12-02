package com.kemall.product.media.domain.exception;

import com.kemall.common.contract.error.ErrorCode;

import java.util.Map;

/**
 * 媒体子域通用业务异常。
 */
public class MediaBusinessException extends MediaDomainException {

    private static final long serialVersionUID = 1L;

    public MediaBusinessException(ErrorCode errorCode) {
        super(errorCode);
    }

    public MediaBusinessException(ErrorCode errorCode, Map<String, Object> context) {
        super(errorCode, context);
    }
}
