package com.kemall.trace.order.domain.model;

import com.kemall.trace.order.domain.exception.OrderBusinessException;
import com.kemall.trace.order.domain.exception.OrderErrorCode;

import java.util.Map;

/**
 * 订单支付状态（trade_order.pay_status / trade_order_group.pay_status）。
 */
public enum PayStatus {

    /** 未支付 */
    UNPAID(0),

    /** 部分支付 */
    PARTIALLY_PAID(1),

    /** 已支付 */
    PAID(2),

    /** 退款中 */
    REFUNDING(3),

    /** 部分退款 */
    PARTIALLY_REFUNDED(4),

    /** 已退款 */
    REFUNDED(5),
    ;

    private final int code;

    PayStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    /**
     * 已支付或进入退款：pay_status >= 2。
     */
    public boolean isPaidOrBeyond() {
        return code >= PAID.code;
    }

    /**
     * 退款相关状态：3/4/5。
     */
    public boolean isRefundState() {
        return this == REFUNDING || this == PARTIALLY_REFUNDED || this == REFUNDED;
    }

    public static PayStatus fromCode(Integer code) {
        if (code == null) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_AMOUNT_INVALID);
        }
        for (PayStatus status : values()) {
            if (status.code == code) {
                return status;
            }
        }
        throw new OrderBusinessException(OrderErrorCode.ORDER_AMOUNT_INVALID,
                Map.of("code", code));
    }
}
