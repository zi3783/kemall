package com.kemall.trace.order.domain.model;

import com.kemall.trace.order.domain.exception.OrderBusinessException;
import com.kemall.trace.order.domain.exception.OrderErrorCode;

import java.util.Map;

/**
 * 退款单类型（refund_order.refund_type）。
 */
public enum RefundType {

    /** 商品部分退款 */
    PARTIAL(1),

    /** 订单全额退款 */
    FULL(2),

    /** 订单取消退款 */
    CANCEL(3),
    ;

    private final int code;

    RefundType(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public static RefundType fromCode(Integer code) {
        if (code == null) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_REFUND_STATUS_INVALID);
        }
        for (RefundType type : values()) {
            if (type.code == code) {
                return type;
            }
        }
        throw new OrderBusinessException(OrderErrorCode.ORDER_REFUND_STATUS_INVALID, Map.of("refundType", code));
    }
}
