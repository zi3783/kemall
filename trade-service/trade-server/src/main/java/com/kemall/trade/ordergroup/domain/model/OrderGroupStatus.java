package com.kemall.trace.ordergroup.domain.model;

import com.kemall.trace.ordergroup.domain.exception.OrderGroupBusinessException;
import com.kemall.trace.ordergroup.domain.exception.OrderGroupErrorCode;

import java.util.Map;

/**
 * 订单组状态（trade_order_group.status）。
 *
 * <p>订单组状态不是独立状态机，而是由子订单状态按聚合规则推导
 * （见 {@code OrderGroupStatusAggregator}）。</p>
 */
public enum OrderGroupStatus {

    /** 创建中：订单组已建，子订单尚未就绪 */
    CREATING(10),

    /** 待支付：子订单均未支付 */
    PENDING_PAYMENT(20),

    /** 部分支付：部分子订单已支付 */
    PARTIALLY_PAID(30),

    /** 已支付：全部子订单已支付（含已完成） */
    PAID(40),

    /** 关闭：全部子订单因系统超时关闭（终态） */
    CLOSED(50),

    /** 取消中：存在取消流程进行中的子订单 */
    CANCELLING(60),

    /** 已取消：全部子订单取消（终态） */
    CANCELLED(70),

    /** 部分取消：部分子订单取消、其余已支付/完成（终态） */
    PARTIALLY_CANCELLED(80),
    ;

    private final int code;

    OrderGroupStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    /**
     * 终态：50 / 70 / 80。
     */
    public boolean isTerminal() {
        return this == CLOSED || this == CANCELLED || this == PARTIALLY_CANCELLED;
    }

    /**
     * 可发起组取消的状态：10/20/30/40。
     */
    public boolean isCancellableState() {
        return this == CREATING || this == PENDING_PAYMENT
                || this == PARTIALLY_PAID || this == PAID;
    }

    public static OrderGroupStatus fromCode(Integer code) {
        if (code == null) {
            throw new OrderGroupBusinessException(OrderGroupErrorCode.GROUP_STATUS_INVALID);
        }
        for (OrderGroupStatus status : values()) {
            if (status.code == code) {
                return status;
            }
        }
        throw new OrderGroupBusinessException(OrderGroupErrorCode.GROUP_STATUS_INVALID,
                Map.of("code", code));
    }
}
