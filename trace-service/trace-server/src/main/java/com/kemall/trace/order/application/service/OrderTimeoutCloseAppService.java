package com.kemall.trace.order.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.trace.operation.domain.model.OperationTriggerType;
import com.kemall.trace.operation.domain.model.OrderOperation;
import com.kemall.trace.operation.domain.model.OrderOperationType;
import com.kemall.trace.operation.domain.repository.OrderOperationRepository;
import com.kemall.trace.order.domain.exception.OrderBusinessException;
import com.kemall.trace.order.domain.exception.OrderErrorCode;
import com.kemall.trace.order.domain.gateway.InventoryReservationGateway;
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
 * 支付超时自动关闭（最小闭环）。
 *
 * <p>流程（遵守 DDL 约束 2：不跨 RPC 持有本地事务）：</p>
 * <ol>
 *   <li>无事务预检：订单仍为 20 待支付才继续（已支付/已取消/已关闭直接忽略）；</li>
 *   <li>Pay 关单：本期 Pay 为契约占位、无支付单记录，跳过（Pay 接入后在此关闭支付单，
 *       close-vs-pay 串行化由 Pay 保证，约束 3）；</li>
 *   <li>RPC 释放库存预占：固定幂等键 {@code TIMEOUT:{orderNo}}，失败抛出由 Kafka 重试，
 *       同键重放不产生重复释放（约束 5）；</li>
 *   <li>本地事务关单：行锁 + 状态复核 → 20 → 70 已关闭 + 状态日志 + 操作记录 + 组聚合回写。</li>
 * </ol>
 */
@Service
@RequiredArgsConstructor
public class OrderTimeoutCloseAppService {

    private final OrderRepository orderRepository;

    private final OrderGroupRepository orderGroupRepository;

    private final OrderOperationRepository operationRepository;

    private final OrderStatusLogRepository statusLogRepository;

    private final InventoryReservationGateway inventoryReservationGateway;

    /**
     * 超时关闭入口（Kafka 超时事件驱动，tenantId/orderNo 来自事件载荷）。
     *
     * @return true=已关闭或无需处理；异常=释放失败等，交由消费者重试
     */
    public boolean closeByTimeout(long tenantId, String orderNo) {
        TradeOrder snapshot = orderRepository.findByOrderNo(tenantId, orderNo)
                .orElse(null);
        if (snapshot == null || snapshot.getStatus() != OrderStatus.AWAITING_PAYMENT) {
            return true;
        }

        // 释放预占（无本地事务包裹 RPC；同幂等键重放安全）
        inventoryReservationGateway.releaseByOrder(tenantId, snapshot.getShopId(),
                "TIMEOUT:" + orderNo, orderNo);

        closeInLocalTx(tenantId, orderNo);
        return true;
    }

    @Transactional(rollbackFor = Exception.class)
    public void closeInLocalTx(long tenantId, String orderNo) {
        TradeOrder order = orderRepository.findByOrderNoForUpdate(tenantId, orderNo)
                .orElseThrow(() -> new OrderBusinessException(OrderErrorCode.ORDER_NOT_FOUND,
                        Map.of("orderNo", orderNo)));
        if (order.getStatus() != OrderStatus.AWAITING_PAYMENT) {
            return; // 并发下已被支付/取消/关闭，幂等忽略
        }
        order.closeByTimeout(LocalDateTime.now());
        orderRepository.update(order);

        OrderOperation operation = OrderOperation.start(IdWorker.getId(), tenantId, order.getShopId(),
                order.getId(), null, "OP-TIMEOUT-" + orderNo,
                OrderOperationType.CANCEL_ORDER, OperationTriggerType.SYSTEM_TIMEOUT,
                "TIMEOUT:" + orderNo, null, null, 4, null);
        operation.markSuccess("CLOSED", "支付超时关闭");
        operationRepository.save(operation);
        statusLogRepository.append(OrderStatusLog.forOrder(tenantId, order.getShopId(),
                order.getId(), OrderStatus.AWAITING_PAYMENT.code(), OrderStatus.CLOSED.code(),
                operation.getId(), 4, null, "支付超时，系统自动关闭"));

        if (order.getOrderGroupId() != null) {
            aggregateGroup(tenantId, order.getOrderGroupId());
        }
    }

    private void aggregateGroup(long tenantId, long orderGroupId) {
        TradeOrderGroup group = orderGroupRepository.findByIdForUpdate(tenantId, orderGroupId)
                .orElseThrow(() -> new OrderBusinessException(OrderErrorCode.ORDER_NOT_FOUND,
                        Map.of("orderGroupId", orderGroupId)));
        List<TradeOrder> children = orderRepository.findByGroupId(tenantId, orderGroupId);
        List<OrderGroupChildSnapshot> snapshots = children.stream()
                .map(c -> new OrderGroupChildSnapshot(c.getId(), c.getStatus(), c.getPayStatus(),
                        c.getCancelStatus(), c.getAmount()))
                .toList();
        group.applyAggregation(OrderGroupStatusAggregator.aggregate(snapshots));
        orderGroupRepository.update(group);
    }
}
