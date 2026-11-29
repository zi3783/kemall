package com.kemall.common.contract.error;

import lombok.Getter;

import java.util.Collections;
import java.util.Map;

/**
 * 业务异常基类。各服务子域异常继承本类。
 */
@Getter
public class BusinessException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final ErrorCode errorCode;

    private final transient Map<String, Object> context;

    public BusinessException(ErrorCode errorCode) {
        this(errorCode, null, null);
    }

    public BusinessException(ErrorCode errorCode, Map<String, Object> context) {
        this(errorCode, context, null);
    }

    public BusinessException(ErrorCode errorCode, Throwable cause) {
        this(errorCode, null, cause);
    }

    public BusinessException(ErrorCode errorCode, Map<String, Object> context, Throwable cause) {
        super(errorCode == null ? "unknown error" : errorCode.getMessage(), cause);
        this.errorCode = errorCode;
        this.context = context == null ? Collections.emptyMap() : Collections.unmodifiableMap(context);
    }

    public Integer getCode() {
        return errorCode == null ? ErrorCodes.SYSTEM_ERROR.getCode() : errorCode.getCode();
    }

    public int httpStatus() {
        return errorCode == null ? 500 : errorCode.httpStatus();
    }

    public boolean isExpected() {
        return true;
    }
}
