package com.kemall.inventory.reservation.domain.exception;

import com.kemall.common.contract.error.BusinessException;
import com.kemall.common.contract.error.ErrorCode;

import java.util.Map;

/**
 * 库存预占子域业务异常。
 */
public class ReservationBusinessException extends BusinessException {

    private static final long serialVersionUID = 1L;

    public ReservationBusinessException(ErrorCode errorCode) {
        super(errorCode);
    }

    public ReservationBusinessException(ErrorCode errorCode, Map<String, Object> context) {
        super(errorCode, context);
    }
}
