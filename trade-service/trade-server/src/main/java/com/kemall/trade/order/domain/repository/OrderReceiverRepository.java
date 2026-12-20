package com.kemall.trade.order.domain.repository;

import com.kemall.trade.order.domain.model.OrderReceiver;

import java.util.Optional;

/**
 * 订单收货地址快照仓储端口。
 */
public interface OrderReceiverRepository {

    void save(OrderReceiver receiver);

    Optional<OrderReceiver> findByOrderId(long tenantId, long orderId);
}
