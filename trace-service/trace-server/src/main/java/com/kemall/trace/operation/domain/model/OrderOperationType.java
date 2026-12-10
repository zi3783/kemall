package com.kemall.trace.operation.domain.model;

import com.kemall.trace.operation.domain.exception.OperationBusinessException;
import com.kemall.trace.operation.domain.exception.OperationErrorCode;

import java.util.Map;

/**
 * 订单操作类型（order_operation.operation_type）。
 *
 * <p>与 DDL CHECK 约束 chk_operation_scope 对应：
 * 店铺级操作（1-4）要求 shop_id &gt; 0 且关联子订单；
 * 组级操作（5-6）要求 shop_id = 0 且关联订单组。</p>
 */
public enum OrderOperationType {

    /** 创建订单（店铺级） */
    CREATE_ORDER(1),

    /** 取消订单（店铺级） */
    CANCEL_ORDER(2),

    /** 确认收货（店铺级） */
    CONFIRM_RECEIPT(3),

    /** 其他店铺操作（店铺级） */
    SHOP_OTHER(4),

    /** 创建订单组（组级） */
    CREATE_ORDER_GROUP(5),

    /** 取消订单组（组级） */
    CANCEL_ORDER_GROUP(6),
    ;

    private final int code;

    OrderOperationType(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    /**
     * 店铺级操作：1-4（shop_id > 0 且必须关联子订单）。
     */
    public boolean isShopLevel() {
        return code >= 1 && code <= 4;
    }

    /**
     * 组级操作：5-6（shop_id = 0 且必须关联订单组）。
     */
    public boolean isGroupLevel() {
        return code >= 5 && code <= 6;
    }

    public static OrderOperationType fromCode(Integer code) {
        if (code == null) {
            throw new OperationBusinessException(OperationErrorCode.OPERATION_STATUS_INVALID);
        }
        for (OrderOperationType type : values()) {
            if (type.code == code) {
                return type;
            }
        }
        throw new OperationBusinessException(OperationErrorCode.OPERATION_STATUS_INVALID,
                Map.of("code", code));
    }
}
