package com.kemall.trace.ordergroup.domain.model;

import com.kemall.trace.order.domain.model.OrderAmount;
import com.kemall.trace.order.domain.model.OrderStatus;
import com.kemall.trace.order.domain.model.PayStatus;
import com.kemall.trace.order.domain.model.CancelStatus;

/**
 * 子订单快照（订单组聚合规则/取消预检的入参值对象）。
 *
 * <p>由应用层把 {@code TradeOrder} 聚合映射为本快照后传入 ordergroup 子域，
 * 使订单组不直接依赖订单聚合的内部结构（单向依赖：ordergroup → order 的枚举契约）。</p>
 */
public record OrderGroupChildSnapshot(
        Long orderId,
        OrderStatus status,
        PayStatus payStatus,
        CancelStatus cancelStatus,
        OrderAmount amount) {

    public OrderGroupChildSnapshot {
        if (orderId == null || status == null || payStatus == null
                || cancelStatus == null || amount == null) {
            throw new IllegalArgumentException("子订单快照字段不完整");
        }
    }
}
