package com.kemall.trace.order.domain.model;

import com.kemall.trace.order.domain.exception.OrderBusinessException;
import com.kemall.trace.order.domain.exception.OrderErrorCode;

import java.util.Map;

/**
 * 订单履约状态（trade_order.fulfillment_status）。
 */
public enum FulfillmentStatus {

    /** 未履约 */
    NONE(0),

    /** 部分履约（部分子商品已发货） */
    PARTIAL(1),

    /** 已发货（全部子商品发货完成，等待确认收货） */
    SHIPPED(2),

    /** 已完成（确认收货） */
    COMPLETED(3),
    ;

    private final int code;

    FulfillmentStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public static FulfillmentStatus fromCode(Integer code) {
        if (code == null) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_STATUS_INVALID);
        }
        for (FulfillmentStatus status : values()) {
            if (status.code == code) {
                return status;
            }
        }
        throw new OrderBusinessException(OrderErrorCode.ORDER_STATUS_INVALID,
                Map.of("code", code));
    }
}
