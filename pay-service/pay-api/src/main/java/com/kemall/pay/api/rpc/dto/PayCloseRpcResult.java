package com.kemall.pay.api.rpc.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 按订单号关闭支付单的结果。
 *
 * <p>用于消除「下单创建支付单」与「取消/超时关闭」的竞态：调用方不必等支付单创建完成，
 * 直接按订单号登记关闭意图，由 Pay 侧用唯一键 + 行锁保证两种意图按确定顺序收敛，
 * 不依赖任何时间窗口。</p>
 *
 * <ul>
 *   <li>{@link #OUTCOME_CLOSED}：Pay 侧支付单已存在，本次已（或此前已）关闭，
 *       {@code paymentNo}/{@code paymentStatus} 有值；</li>
 *   <li>{@link #OUTCOME_REGISTERED}：支付单尚未创建，关闭意图已登记；
 *       创建路径段②会读到该登记并把支付单直接创建为「4已关闭」，
 *       并以 {@code PAYMENT_CREATED} 事件（status=4）回调交易服务，
 *       {@code paymentNo}/{@code paymentStatus} 为 null。</li>
 * </ul>
 */
@Data
public class PayCloseRpcResult implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 支付单已存在并已关闭 */
    public static final String OUTCOME_CLOSED = "CLOSED";

    /** 支付单尚未创建，关闭意图已登记 */
    public static final String OUTCOME_REGISTERED = "REGISTERED";

    /** 结果类型：CLOSED / REGISTERED */
    private String outcome;

    /** Pay 支付单号，REGISTERED 时为 null */
    private String paymentNo;

    /** 关闭后的支付状态（Pay 字典），REGISTERED 时为 null */
    private Integer paymentStatus;

    /** 是否已确认关闭（CLOSED 分支为 true） */
    public boolean isClosed() {
        return OUTCOME_CLOSED.equals(outcome);
    }
}
