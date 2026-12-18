package com.kemall.trace.order.domain.model;

import com.kemall.trace.order.domain.exception.OrderBusinessException;
import com.kemall.trace.order.domain.exception.OrderErrorCode;

import java.util.Map;

/**
 * 订单取消状态（trade_order.cancel_status / trade_order_group.cancel_status）。
 */
public enum CancelStatus {

    /** 无取消 */
    NONE(0),

    /** 已申请（取消请求已受理） */
    REQUESTED(1),

    /** 处理中（释放库存/退款/补偿入库进行中） */
    PROCESSING(2),

    /** 成功（取消/关闭终态已达成） */
    SUCCEEDED(3),

    /** 异常待恢复（取消流程中断，需人工或重试恢复） */
    FAILED_PENDING_RECOVERY(4),
    ;

    private final int code;

    CancelStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    /**
     * 可发起新取消申请的状态：无取消（0）或异常待恢复（4，允许重新推进）。
     */
    public boolean isRequestable() {
        return this == NONE || this == FAILED_PENDING_RECOVERY;
    }

    /**
     * 取消流程进行中：1/2。
     */
    public boolean isInProgress() {
        return this == REQUESTED || this == PROCESSING;
    }

    public static CancelStatus fromCode(Integer code) {
        if (code == null) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_STATUS_INVALID);
        }
        for (CancelStatus status : values()) {
            if (status.code == code) {
                return status;
            }
        }
        throw new OrderBusinessException(OrderErrorCode.ORDER_STATUS_INVALID,
                Map.of("code", code));
    }
}
