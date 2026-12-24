package com.kemall.marketing.common.exception;

import com.kemall.common.contract.error.BusinessException;
import com.kemall.common.contract.error.ErrorCode;

import java.util.Map;

/**
 * 营销服务业务异常。
 *
 * <p>统一使用 {@link MarketingErrorCode}，携带业务上下文便于日志定位。</p>
 */
public class MarketingBusinessException extends BusinessException {

    public MarketingBusinessException(ErrorCode errorCode) {
        super(errorCode);
    }

    public MarketingBusinessException(ErrorCode errorCode, Map<String, Object> context) {
        super(errorCode, context);
    }

    public MarketingBusinessException(ErrorCode errorCode, Throwable cause) {
        super(errorCode, cause);
    }

    public MarketingBusinessException(ErrorCode errorCode, Map<String, Object> context, Throwable cause) {
        super(errorCode, context, cause);
    }
}
