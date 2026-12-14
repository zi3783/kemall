package com.kemall.trace.order.infrastructure.persistence.repository;

import com.kemall.trace.order.domain.model.OrderStatusLog;
import com.kemall.trace.order.domain.repository.OrderStatusLogRepository;
import com.kemall.trace.order.infrastructure.persistence.entity.OrderStatusLogPO;
import com.kemall.trace.order.infrastructure.persistence.mapper.OrderStatusLogMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 订单状态日志仓储实现（append-only）。
 */
@Repository
@RequiredArgsConstructor
public class OrderStatusLogRepositoryImpl implements OrderStatusLogRepository {

    private final OrderStatusLogMapper statusLogMapper;

    @Override
    public void appendAll(List<OrderStatusLog> logs) {
        if (logs == null || logs.isEmpty()) {
            return;
        }
        for (OrderStatusLog log : logs) {
            statusLogMapper.insert(toPO(log));
        }
    }

    private OrderStatusLogPO toPO(OrderStatusLog log) {
        OrderStatusLogPO po = new OrderStatusLogPO();
        po.setId(log.getId());
        po.setTenantId(log.getTenantId());
        po.setShopId(log.getShopId());
        po.setAggregateType(log.getAggregateType());
        po.setOrderId(log.getOrderId());
        po.setOrderGroupId(log.getOrderGroupId());
        po.setFromStatus(log.getFromStatus());
        po.setToStatus(log.getToStatus());
        po.setOperationId(log.getOperationId());
        po.setReasonType(log.getReasonType());
        po.setReason(log.getReason());
        po.setOperatorType(log.getOperatorType());
        po.setOperatorId(log.getOperatorId());
        return po;
    }
}
