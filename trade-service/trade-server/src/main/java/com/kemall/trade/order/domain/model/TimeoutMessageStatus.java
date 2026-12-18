package com.kemall.trace.order.domain.model;

import com.kemall.trace.order.domain.exception.OrderBusinessException;
import com.kemall.trace.order.domain.exception.OrderErrorCode;

import java.util.Map;

/**
 * 超时消息投递状态（trade_order.timeout_message_status）。
 */
public enum TimeoutMessageStatus {

    /** 未投递 */
    NOT_DISPATCHED(0),

    /** 已投递（Kafka 延迟消息已发出） */
    DISPATCHED(1),

    /** 投递失败待恢复（outbox 重试） */
    DISPATCH_FAILED(2),
    ;

    private final int code;

    TimeoutMessageStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public static TimeoutMessageStatus fromCode(Integer code) {
        if (code == null) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_STATUS_INVALID);
        }
        for (TimeoutMessageStatus status : values()) {
            if (status.code == code) {
                return status;
            }
        }
        throw new OrderBusinessException(OrderErrorCode.ORDER_STATUS_INVALID,
                Map.of("code", code));
    }
}
