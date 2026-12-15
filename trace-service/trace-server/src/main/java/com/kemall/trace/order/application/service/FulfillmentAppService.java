package com.kemall.trace.order.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.trace.operation.domain.model.OperationTriggerType;
import com.kemall.trace.operation.domain.model.OrderOperation;
import com.kemall.trace.operation.domain.model.OrderOperationType;
import com.kemall.trace.operation.domain.repository.OrderOperationRepository;
import com.kemall.trace.order.domain.exception.OrderBusinessException;
import com.kemall.trace.order.domain.exception.OrderErrorCode;
import com.kemall.trace.order.domain.model.FulfillmentStatus;
import com.kemall.trace.order.domain.model.OrderStatus;
import com.kemall.trace.order.domain.model.OrderStatusLog;
import com.kemall.trace.order.domain.model.TradeOrder;
import com.kemall.trace.order.domain.repository.OrderRepository;
import com.kemall.trace.order.domain.repository.OrderStatusLogRepository;
import com.kemall.trace.ordergroup.domain.model.OrderGroupChildSnapshot;
import com.kemall.trace.ordergroup.domain.model.TradeOrderGroup;
import com.kemall.trace.ordergroup.domain.repository.OrderGroupRepository;
import com.kemall.trace.ordergroup.domain.service.OrderGroupStatusAggregator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 履约状态应用服务（消费 Fulfillment 服务的发货/签收事件）。
 *
 * <p>本阶段不实现 Fulfillment 服务，仅提供事件消费入口与状态推进：
 * 30 已支付 →（首个发货事件）40 履约中 + 履约进度；40 → 50 已完成（签收）。
 * 重复事件按状态幂等忽略；明细级发货数量不落库（不加 DDL 列）。</p>
 */
@Service
@RequiredArgsConstructor
public class FulfillmentAppService {

    private final OrderRepository orderRepository;

    private final OrderGroupRepository orderGroupRepository;

    private final OrderOperationRepository operationRepository;

    private final OrderStatusLogRepository statusLogRepository;

    /**
     * 发货事件：partial=true 部分发货（履约 1），false 全部发货（履约 2）。
     */
    @Transactional(rollbackFor = Exception.class)
    public void onShipped(long tenantId, String orderNo, boolean partial) {
        TradeOrder order = orderRepository.findByOrderNoForUpdate(tenantId, orderNo)
                .orElseThrow(() -> new OrderBusinessException(OrderErrorCode.ORDER_NOT_FOUND,
                        Map.of("orderNo", orderNo)));
        if (order.getStatus() == OrderStatus.COMPLETED
                || order.getStatus() == OrderStatus.CANCELLED
                || order.getStatus() == OrderStatus.CLOSED) {
            return; // 终态：幂等忽略
        }
        FulfillmentStatus target = partial ? FulfillmentStatus.PARTIAL : FulfillmentStatus.SHIPPED;
        OrderStatus fromStatus = order.getStatus();
        if (order.getStatus() == OrderStatus.PAID) {
            order.startFulfillment();
        } else if (order.getStatus() != OrderStatus.FULFILLING) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_FULFILLMENT_STATE_INVALID,
                    Map.of("orderNo", orderNo, "status", String.valueOf(order.getStatus())));
        }
        if (order.getFulfillmentStatus() == target) {
            return; // 同一履约进度重复事件：幂等忽略
        }
        order.updateFulfillmentProgress(target);
        orderRepository.update(order);

        OrderOperation operation = OrderOperation.start(IdWorker.getId(), tenantId, order.getShopId(),
                order.getId(), null, "OP-SHIP-" + orderNo, OrderOperationType.SHOP_OTHER,
                OperationTriggerType.MERCHANT, "SHIP:" + orderNo, null, null, 2, null);
        operation.markSuccess("SHIPPED", partial ? "部分发货" : "全部发货");
        operationRepository.save(operation);
        statusLogRepository.append(OrderStatusLog.forOrder(tenantId, order.getShopId(), order.getId(),
                fromStatus.code(), order.getStatus().code(), operation.getId(), 2, null,
                partial ? "履约进度：部分发货" : "履约进度：已发货"));

        aggregateGroupIfPresent(tenantId, order.getOrderGroupId());
    }

    /**
     * 签收事件：40 履约中 → 50 已完成。
     */
    @Transactional(rollbackFor = Exception.class)
    public void onReceived(long tenantId, String orderNo) {
        TradeOrder order = orderRepository.findByOrderNoForUpdate(tenantId, orderNo)
                .orElseThrow(() -> new OrderBusinessException(OrderErrorCode.ORDER_NOT_FOUND,
                        Map.of("orderNo", orderNo)));
        if (order.getStatus() == OrderStatus.COMPLETED) {
            return; // 幂等忽略
        }
        if (order.getStatus() != OrderStatus.FULFILLING) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_NOT_FULFILLING,
                    Map.of("orderNo", orderNo, "status", String.valueOf(order.getStatus())));
        }
        order.confirmReceipt();
        orderRepository.update(order);

        OrderOperation operation = OrderOperation.start(IdWorker.getId(), tenantId, order.getShopId(),
                order.getId(), null, "OP-RECEIPT-" + orderNo, OrderOperationType.CONFIRM_RECEIPT,
                OperationTriggerType.USER, "RECEIPT:" + orderNo, null, null, 1, order.getUserId());
        operation.markSuccess("COMPLETED", "确认收货完成");
        operationRepository.save(operation);
        statusLogRepository.append(OrderStatusLog.forOrder(tenantId, order.getShopId(), order.getId(),
                OrderStatus.FULFILLING.code(), OrderStatus.COMPLETED.code(), operation.getId(), 1,
                order.getUserId(), "确认收货"));

        aggregateGroupIfPresent(tenantId, order.getOrderGroupId());
    }

    /**
     * C 端确认收货（用户主动）。
     */
    public void confirmReceiptByConsumer(long tenantId, long userId, String orderNo) {
        TradeOrder order = orderRepository.findByOrderNo(tenantId, orderNo)
                .orElseThrow(() -> new OrderBusinessException(OrderErrorCode.ORDER_NOT_FOUND,
                        Map.of("orderNo", orderNo)));
        if (!Long.valueOf(userId).equals(order.getUserId())) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_OWNERSHIP_INVALID,
                    Map.of("orderNo", orderNo));
        }
        onReceived(tenantId, orderNo);
    }

    private void aggregateGroupIfPresent(long tenantId, Long orderGroupId) {
        if (orderGroupId == null) {
            return;
        }
        TradeOrderGroup group = orderGroupRepository.findByIdForUpdate(tenantId, orderGroupId).orElse(null);
        if (group == null) {
            return;
        }
        List<TradeOrder> children = orderRepository.findByGroupId(tenantId, orderGroupId);
        List<OrderGroupChildSnapshot> snapshots = children.stream()
                .map(c -> new OrderGroupChildSnapshot(c.getId(), c.getStatus(), c.getPayStatus(),
                        c.getCancelStatus(), c.getAmount()))
                .toList();
        group.applyAggregation(OrderGroupStatusAggregator.aggregate(snapshots));
        orderGroupRepository.update(group);
    }
}
