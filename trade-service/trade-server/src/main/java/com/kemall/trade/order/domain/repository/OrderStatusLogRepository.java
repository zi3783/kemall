package com.kemall.trace.order.domain.repository;

import com.kemall.trace.order.domain.model.OrderStatusLog;

import java.util.List;

/**
 * 订单状态日志仓储端口（append-only：只追加与查询，无更新/删除）。
 */
public interface OrderStatusLogRepository {

    /**
     * 批量追加（调用方按主键升序传入，仓储不再重排）。
     */
    void appendAll(List<OrderStatusLog> logs);

    default void append(OrderStatusLog log) {
        appendAll(List.of(log));
    }
}
