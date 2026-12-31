package com.kemall.seckill.error;

import com.kemall.common.contract.error.BusinessException;
import com.kemall.common.contract.error.ErrorCode;

import java.util.Map;

/**
 * 秒杀业务异常（可预期失败，不透传堆栈给前端）。
 */
public class SeckillBusinessException extends BusinessException {

    private static final long serialVersionUID = 1L;

    public SeckillBusinessException(ErrorCode errorCode) {
        super(errorCode);
    }

    public SeckillBusinessException(ErrorCode errorCode, Map<String, Object> context) {
        super(errorCode, context);
    }

    public SeckillBusinessException(ErrorCode errorCode, Map<String, Object> context, Throwable cause) {
        super(errorCode, context, cause);
    }

    /**
     * 带单个字段定位信息的异常，便于前端精确提示（field/value 会回传）。
     */
    public static SeckillBusinessException of(ErrorCode errorCode, String field, Object value) {
        return new SeckillBusinessException(errorCode, Map.<String, Object>of(field, String.valueOf(value)));
    }
}
