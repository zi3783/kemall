package com.kemall.trace.order.domain.model;

import com.kemall.trace.order.domain.exception.OrderBusinessException;
import com.kemall.trace.order.domain.exception.OrderErrorCode;

import java.util.Map;
import java.util.Set;

/**
 * 子订单状态（trade_order.status）。
 *
 * <p>状态机（本规则为子订单状态流转规则的唯一权威定义）：</p>
 * <pre>
 * 10 待库存  → 20 待支付（库存预占成功） / 60 已取消（预占失败） / 80 取消中
 * 20 待支付  → 30 已支付（全额支付成功） / 70 已关闭（系统超时关闭） / 80 取消中
 * 30 已支付  → 40 履约中（店铺开始履约） / 80 取消中（已支付取消，退款+库存补偿）
 * 40 履约中  → 50 已完成（确认收货）     / 80 取消中
 * 80 取消中  → 60 已取消（未支付释放预占 / 已支付退款成功+库存补偿完成）
 *              / 70 已关闭（超时关闭流程的终态出口）
 * 50 / 60 / 70 为终态，不可再迁移。
 * </pre>
 *
 * <p>语义区分：60 已取消 = 用户/商家/平台发起的取消终态；
 * 70 已关闭 = 系统超时关闭终态；两者都伴随库存释放（或退款后补偿入库）。</p>
 */
public enum OrderStatus {

    /** 待库存：订单已创建，等待库存预占结果 */
    AWAITING_STOCK(10),

    /** 待支付：预占成功，等待用户支付 */
    AWAITING_PAYMENT(20),

    /** 已支付：全额支付成功，等待店铺履约 */
    PAID(30),

    /** 履约中：店铺处理/发货中 */
    FULFILLING(40),

    /** 已完成：确认收货，终态 */
    COMPLETED(50),

    /** 已取消：用户/商家/平台取消终态 */
    CANCELLED(60),

    /** 已关闭：系统超时关闭终态 */
    CLOSED(70),

    /** 取消中：取消申请已受理，等待释放库存/退款/补偿入库完成 */
    CANCELLING(80),
    ;

    private final int code;

    private static final Map<OrderStatus, Set<OrderStatus>> TRANSITIONS = Map.of(
            AWAITING_STOCK, Set.of(AWAITING_PAYMENT, CANCELLED, CANCELLING),
            AWAITING_PAYMENT, Set.of(PAID, CLOSED, CANCELLING),
            PAID, Set.of(FULFILLING, CANCELLING),
            FULFILLING, Set.of(COMPLETED, CANCELLING),
            CANCELLING, Set.of(CANCELLED, CLOSED)
    );

    OrderStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    /**
     * 终态：50 已完成 / 60 已取消 / 70 已关闭。
     */
    public boolean isTerminal() {
        return this == COMPLETED || this == CANCELLED || this == CLOSED;
    }

    /**
     * 可发起取消的状态：10/20/30/40（未终态且未处于取消中）。
     */
    public boolean isCancellableState() {
        return this == AWAITING_STOCK || this == AWAITING_PAYMENT
                || this == PAID || this == FULFILLING;
    }

    /**
     * 已支付状态：30/40/50（30 起进入退款/履约语义）。
     */
    public boolean isPaidState() {
        return this == PAID || this == FULFILLING || this == COMPLETED;
    }

    /**
     * 状态机合法性校验：不允许的迁移抛 45012。
     */
    public void assertCanTransitionTo(OrderStatus target) {
        if (!canTransitionTo(target)) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_STATUS_INVALID,
                    Map.of("from", this.code, "to", target.code));
        }
    }

    public boolean canTransitionTo(OrderStatus target) {
        Set<OrderStatus> allowed = TRANSITIONS.get(this);
        return allowed != null && allowed.contains(target);
    }

    public static OrderStatus fromCode(Integer code) {
        if (code == null) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_STATUS_INVALID);
        }
        for (OrderStatus status : values()) {
            if (status.code == code) {
                return status;
            }
        }
        throw new OrderBusinessException(OrderErrorCode.ORDER_STATUS_INVALID,
                Map.of("code", code));
    }
}
