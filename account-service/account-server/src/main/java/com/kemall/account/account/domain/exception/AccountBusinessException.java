package com.kemall.account.account.domain.exception;

import com.kemall.common.contract.error.BusinessException;
import com.kemall.common.contract.error.ErrorCode;

import java.util.Map;

/**
 * 账户子域业务异常。
 */
public class AccountBusinessException extends BusinessException {

    private static final long serialVersionUID = 1L;

    public AccountBusinessException(ErrorCode errorCode) {
        super(errorCode);
    }

    public AccountBusinessException(ErrorCode errorCode, Map<String, Object> context) {
        super(errorCode, context);
    }
}
