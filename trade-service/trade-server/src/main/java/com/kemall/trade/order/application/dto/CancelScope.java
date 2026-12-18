package com.kemall.trade.order.application.dto;

/**
 * 取消作用域。
 */
public enum CancelScope {

    /** 子订单取消 */
    ORDER,

    /** 订单组取消（all-or-nothing 预检 + 逐子订单执行） */
    GROUP,
}
