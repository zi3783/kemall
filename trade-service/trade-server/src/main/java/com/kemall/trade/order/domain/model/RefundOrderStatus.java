package com.kemall.trade.order.domain.model;

import com.kemall.trade.order.domain.exception.OrderBusinessException;
import com.kemall.trade.order.domain.exception.OrderErrorCode;

import java.util.Map;

/**
 * 退款单状态（refund_order.status）。
 *
 * <p>本期跳过审核：0 申请中 → 2 退款处理中 → 3 退款成功 / 4 退款失败；5 已关闭预留。</p>
 */
public enum RefundOrderStatus {

    /** 申请中 */
    APPLIED(0),

    /** 审核通过（预留，本期不走） */
    APPROVED(1),

    /** 退款处理中 */
    PROCESSING(2),

    /** 退款成功 */
    SUCCESS(3),

    /** 退款失败 */
    FAILED(4),

    /** 已关闭 */
    CLOSED(5),
    ;

    private final int code;

    RefundOrderStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public boolean isSuccess() {
        return this == SUCCESS;
    }

    public boolean isFinal() {
        return this == SUCCESS || this == FAILED || this == CLOSED;
    }

    public static RefundOrderStatus fromCode(Integer code) {
        if (code == null) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_REFUND_STATUS_INVALID);
        }
        for (RefundOrderStatus status : values()) {
            if (status.code == code) {
                return status;
            }
        }
        throw new OrderBusinessException(OrderErrorCode.ORDER_REFUND_STATUS_INVALID, Map.of("code", code));
    }
}
