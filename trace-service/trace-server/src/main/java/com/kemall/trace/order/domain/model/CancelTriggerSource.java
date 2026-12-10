package com.kemall.trace.order.domain.model;

import com.kemall.trace.order.domain.exception.OrderBusinessException;
import com.kemall.trace.order.domain.exception.OrderErrorCode;

import java.util.Map;

/**
 * 取消触发来源（trade_order.cancel_requested_by_type /
 * trade_order_group.cancel_requested_by_type）。
 *
 * <p>订单与订单组共用同一取值字典，放于 order 子域供 ordergroup 复用。</p>
 */
public enum CancelTriggerSource {

    /** 消费者 */
    CONSUMER(1),

    /** 店铺成员 */
    SHOP_MEMBER(2),

    /** 平台运营 */
    PLATFORM_OPERATOR(3),

    /** 系统（超时关闭等） */
    SYSTEM(4),
    ;

    private final int code;

    CancelTriggerSource(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public boolean isSystem() {
        return this == SYSTEM;
    }

    public static CancelTriggerSource fromCode(Integer code) {
        if (code == null) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_STATUS_INVALID);
        }
        for (CancelTriggerSource source : values()) {
            if (source.code == code) {
                return source;
            }
        }
        throw new OrderBusinessException(OrderErrorCode.ORDER_STATUS_INVALID,
                Map.of("code", code));
    }
}
