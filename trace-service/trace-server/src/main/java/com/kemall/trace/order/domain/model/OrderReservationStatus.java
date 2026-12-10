package com.kemall.trace.order.domain.model;

import com.kemall.trace.order.domain.exception.OrderBusinessException;
import com.kemall.trace.order.domain.exception.OrderErrorCode;

import java.util.Map;

/**
 * 订单侧库存预占状态投影（trade_order.reservation_status）。
 *
 * <p>仅记录跨服务引用的预占结果，预占本体归 inventory-service 所有；
 * 5 未知 表示预占 RPC 结果未知，等待同幂等身份重放确认。</p>
 */
public enum OrderReservationStatus {

    /** 无预占 */
    NONE(0),

    /** 已预占（等待支付后扣减或超时释放） */
    RESERVED(1),

    /** 已扣减（支付成功，预占转扣减） */
    DEDUCTED(2),

    /** 已释放（未支付关闭/取消） */
    RELEASED(3),

    /** 已过期（inventory 侧过期释放任务释放） */
    EXPIRED(4),

    /** 未知（预占 RPC 结果未知，待同幂等身份重放） */
    UNKNOWN(5),
    ;

    private final int code;

    OrderReservationStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    /**
     * 预占仍占用库存：1 已预占。
     */
    public boolean isOccupying() {
        return this == RESERVED;
    }

    /**
     * 预占已终结：2/3/4。
     */
    public boolean isClosed() {
        return this == DEDUCTED || this == RELEASED || this == EXPIRED;
    }

    public static OrderReservationStatus fromCode(Integer code) {
        if (code == null) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_RESERVATION_STATE_INVALID);
        }
        for (OrderReservationStatus status : values()) {
            if (status.code == code) {
                return status;
            }
        }
        throw new OrderBusinessException(OrderErrorCode.ORDER_RESERVATION_STATE_INVALID,
                Map.of("code", code));
    }
}
