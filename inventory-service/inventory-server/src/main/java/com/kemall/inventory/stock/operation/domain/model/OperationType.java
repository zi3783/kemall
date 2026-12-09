package com.kemall.inventory.stock.operation.domain.model;

import com.kemall.inventory.stock.operation.domain.exception.OperationBusinessException;
import com.kemall.inventory.stock.operation.domain.exception.OperationErrorCode;

/**
 * 库存操作类型。
 *
 * <p>V1 实际接入 INITIALIZE / INBOUND / ADJUST；
 * RESERVE / DEDUCT / RELEASE / EXPIRE 为预占（P5）预留。</p>
 */
public enum OperationType {

    INITIALIZE,
    INBOUND,
    ADJUST,
    RESERVE,
    DEDUCT,
    RELEASE,
    EXPIRE,
    ;

    public static OperationType fromCode(String code) {
        if (code == null || code.isBlank()) {
            throw new OperationBusinessException(OperationErrorCode.OPERATION_TYPE_INVALID);
        }
        try {
            return OperationType.valueOf(code.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new OperationBusinessException(OperationErrorCode.OPERATION_TYPE_INVALID);
        }
    }
}
