package com.kemall.trace.order.application.tcc;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.trace.operation.domain.model.OperationTriggerType;
import com.kemall.trace.operation.domain.model.OrderOperation;
import com.kemall.trace.operation.domain.model.OrderOperationType;
import com.kemall.trace.operation.domain.repository.OrderOperationRepository;
import com.kemall.trace.order.application.dto.OrderDraft;
import com.kemall.trace.order.domain.exception.OrderBusinessException;
import com.kemall.trace.order.domain.exception.OrderErrorCode;
import com.kemall.trace.order.domain.model.OrderStatus;
import com.kemall.trace.order.domain.model.OrderStatusLog;
import com.kemall.trace.order.domain.model.TradeOrder;
import com.kemall.trace.order.domain.repository.OrderRepository;
import com.kemall.trace.order.domain.repository.OrderStatusLogRepository;
import com.kemall.trace.ordergroup.domain.model.OrderGroupChildSnapshot;
import com.kemall.trace.ordergroup.domain.model.TradeOrderGroup;
import com.kemall.trace.ordergroup.domain.repository.OrderGroupRepository;
import com.kemall.trace.ordergroup.domain.service.OrderGroupStatusAggregator;
import com.kemall.trace.outbox.domain.model.OutboxMessage;
import com.kemall.trace.outbox.domain.repository.OutboxRepository;
import lombok.RequiredArgsConstructor;
import org.apache.seata.rm.tcc.api.BusinessActionContext;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 订单创建本地 TCC 分支实现。
 *
 * <p>Try/Confirm/Cancel 均在本地事务内执行（Confirm/Cancel 以 REQUIRED 传播
 * 加入 fence 拦截器的事务）；Confirm/Cancel 幂等：目标状态已达成直接跳过，
 * fence 同时保证二阶段重试不产生重复副作用。</p>
 */
@Component
@RequiredArgsConstructor
public class OrderCreateTccActionImpl implements OrderCreateTccAction {

    private final OrderRepository orderRepository;

    private final OrderGroupRepository orderGroupRepository;

    private final OrderOperationRepository operationRepository;

    private final OrderStatusLogRepository statusLogRepository;

    private final OutboxRepository outboxRepository;

    private final ObjectMapper objectMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean tryCreate(BusinessActionContext context, long tenantId, List<String> orderNos,
                             String groupNo, String idempotencyKey, OrderDraft draft) {
        // 同身份重试（RETRY_EXECUTION）：订单已落库则跳过插入，状态由 Confirm/Cancel 推进
        if (!orderRepository.findByOrderNos(tenantId, orderNos).isEmpty()) {
            return true;
        }
        // 订单组先落库（子订单外键依赖组记录）
        if (draft.getGroup() != null) {
            orderGroupRepository.save(draft.getGroup());
        }
        // 子订单按 shopId 升序落库（稳定排序约定）
        draft.getOrders().stream()
                .sorted(Comparator.comparing(TradeOrder::getShopId))
                .forEach(orderRepository::save);

        // 操作记录 + 状态日志
        for (TradeOrder order : draft.getOrders()) {
            OrderOperation operation = OrderOperation.start(IdWorker.getId(), tenantId, order.getShopId(),
                    order.getId(), null, "OP-CREATE-" + order.getOrderNo(),
                    OrderOperationType.CREATE_ORDER, OperationTriggerType.USER,
                    shopIdemKey(idempotencyKey, order.getOrderNo()), draft.getRequestHash(),
                    null, 1, draft.getUserId());
            operationRepository.save(operation);
            statusLogRepository.append(OrderStatusLog.forOrder(tenantId, order.getShopId(),
                    order.getId(), null, OrderStatus.AWAITING_STOCK.code(),
                    operation.getId(), 1, draft.getUserId(), "订单创建（TCC Try）"));
        }
        if (draft.getGroup() != null) {
            TradeOrderGroup group = draft.getGroup();
            OrderOperation groupOperation = OrderOperation.start(IdWorker.getId(), tenantId, 0L,
                    null, group.getId(), "OP-CREATE-" + group.getGroupNo(),
                    OrderOperationType.CREATE_ORDER_GROUP, OperationTriggerType.USER,
                    idempotencyKey, draft.getRequestHash(), null, 1, draft.getUserId());
            operationRepository.save(groupOperation);
            statusLogRepository.append(OrderStatusLog.forGroup(tenantId, group.getId(),
                    null, group.getStatus().code(), groupOperation.getId(), 1, draft.getUserId(),
                    "订单组创建（TCC Try）"));
        }
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean confirm(BusinessActionContext context) {
        long tenantId = longParam(context, "tenantId");
        List<String> orderNos = orderNos(context);
        String idempotencyKey = stringParam(context, "idempotencyKey");
        List<TradeOrder> orders = orderRepository.findByOrderNos(tenantId, orderNos);
        for (TradeOrder order : orders) {
            if (order.getStatus() == OrderStatus.AWAITING_PAYMENT) {
                continue; // 幂等：Confirm 重试
            }
            if (order.getStatus() != OrderStatus.AWAITING_STOCK) {
                throw new OrderBusinessException(OrderErrorCode.ORDER_STATUS_INVALID,
                        Map.of("orderNo", order.getOrderNo(), "phase", "confirm"));
            }
            order.markReserved(order.getReservationId());
            // 绑定超时事件 ID 与状态迁移一次 update（version 只推进一次）
            order.bindTimeoutEvent("TIMEOUT-" + order.getOrderNo());
            orderRepository.update(order);

            OrderOperation operation = findShopOperation(tenantId, idempotencyKey, order.getOrderNo());
            // resultMessage 存订单号：请求级幂等重放（RETURN_SUCCESS_RESULT）据此还原结果
            operation.markSuccess("SUCCESS", order.getOrderNo());
            operationRepository.update(operation);
            statusLogRepository.append(OrderStatusLog.forOrder(tenantId, order.getShopId(),
                    order.getId(), OrderStatus.AWAITING_STOCK.code(), OrderStatus.AWAITING_PAYMENT.code(),
                    operation.getId(), 4, null, "库存预占完成，订单待支付"));

            appendTimeoutOutbox(order);
        }
        aggregateGroupIfPresent(context, tenantId, idempotencyKey, true, orderNos);
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean cancel(BusinessActionContext context) {
        long tenantId = longParam(context, "tenantId");
        List<String> orderNos = orderNos(context);
        String idempotencyKey = stringParam(context, "idempotencyKey");
        List<TradeOrder> orders = orderRepository.findByOrderNos(tenantId, orderNos);
        for (TradeOrder order : orders) {
            if (order.getStatus() == OrderStatus.CANCELLED) {
                continue; // 幂等：Cancel 重试
            }
            if (order.getStatus() != OrderStatus.AWAITING_STOCK) {
                throw new OrderBusinessException(OrderErrorCode.ORDER_STATUS_INVALID,
                        Map.of("orderNo", order.getOrderNo(), "phase", "cancel"));
            }
            order.markReservationFailed();
            orderRepository.update(order);

            OrderOperation operation = findShopOperation(tenantId, idempotencyKey, order.getOrderNo());
            operation.markRejected("GLOBAL_ROLLBACK", "下单全局事务回滚，订单取消");
            operationRepository.update(operation);
            statusLogRepository.append(OrderStatusLog.forOrder(tenantId, order.getShopId(),
                    order.getId(), OrderStatus.AWAITING_STOCK.code(), OrderStatus.CANCELLED.code(),
                    operation.getId(), 4, null, "下单全局事务回滚（TCC Cancel）"));
        }
        aggregateGroupIfPresent(context, tenantId, idempotencyKey, false, orderNos);
        return true;
    }

    // ------------------------------------------------------------------
    // 内部
    // ------------------------------------------------------------------

    /**
     * Confirm 阶段写支付超时事件：nextRetryAt = paymentDeadline，到期由扫描器投递 Kafka。
     * eventId 与订单号绑定（唯一键兜底，Confirm 幂等跳过已处理订单，不会重复写入）。
     */
    private void appendTimeoutOutbox(TradeOrder order) {
        String eventId = order.getTimeoutEventId();
        Map<String, Object> payload = new HashMap<>();
        payload.put("orderNo", order.getOrderNo());
        payload.put("tenantId", order.getTenantId());
        payload.put("shopId", order.getShopId());
        payload.put("orderId", order.getId());
        String json;
        try {
            json = objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_UPSTREAM_RPC_FAILED,
                    Map.of("rule", "timeout payload serialize failed"));
        }
        outboxRepository.save(OutboxMessage.paymentTimeout(eventId, order.getTenantId(),
                order.getShopId(), order.getId(), json, order.getPaymentDeadline()));
    }

    /**
     * 组聚合回写 + 组级操作记录收尾（Confirm 置成功并记录订单号清单供幂等重放；Cancel 置业务拒绝）。
     */
    private void aggregateGroupIfPresent(BusinessActionContext context, long tenantId,
                                         String idempotencyKey, boolean success, List<String> orderNos) {
        String groupNo = (String) context.getActionContext("groupNo");
        if (groupNo == null || groupNo.isBlank()) {
            return;
        }
        TradeOrderGroup group = orderGroupRepository.findByGroupNoForUpdate(tenantId, groupNo)
                .orElseThrow(() -> new OrderBusinessException(OrderErrorCode.ORDER_NOT_FOUND,
                        Map.of("groupNo", groupNo)));
        List<TradeOrder> children = orderRepository.findByGroupId(tenantId, group.getId());
        List<OrderGroupChildSnapshot> snapshots = children.stream()
                .map(c -> new OrderGroupChildSnapshot(c.getId(), c.getStatus(), c.getPayStatus(),
                        c.getCancelStatus(), c.getAmount()))
                .toList();
        group.applyAggregation(OrderGroupStatusAggregator.aggregate(snapshots));
        orderGroupRepository.update(group);

        OrderOperation groupOperation = operationRepository.findByIdempotencyKey(tenantId,
                        OrderOperationType.CREATE_ORDER_GROUP, idempotencyKey)
                .orElseThrow(() -> new OrderBusinessException(OrderErrorCode.ORDER_NOT_FOUND,
                        Map.of("groupNo", groupNo, "rule", "group create operation missing")));
        if (success) {
            // resultCode 存组号、resultMessage 存订单号清单：供请求级幂等重放还原结果
            groupOperation.markSuccess(groupNo, String.join(",", orderNos));
        } else {
            groupOperation.markRejected("GLOBAL_ROLLBACK", "下单全局事务回滚，订单组取消");
        }
        operationRepository.update(groupOperation);
    }

    private OrderOperation findShopOperation(long tenantId, String idempotencyKey, String orderNo) {
        return operationRepository.findByIdempotencyKey(tenantId, OrderOperationType.CREATE_ORDER,
                        shopIdemKey(idempotencyKey, orderNo))
                .orElseThrow(() -> new OrderBusinessException(OrderErrorCode.ORDER_NOT_FOUND,
                        Map.of("orderNo", orderNo, "rule", "create operation missing")));
    }

    private static String shopIdemKey(String idempotencyKey, String orderNo) {
        return idempotencyKey + ":" + orderNo;
    }

    private long longParam(BusinessActionContext context, String name) {
        Object value = context.getActionContext(name);
        if (value instanceof Number number) {
            return number.longValue();
        }
        return Long.parseLong(String.valueOf(value));
    }

    private String stringParam(BusinessActionContext context, String name) {
        Object value = context.getActionContext(name);
        if (value == null) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_ITEM_INVALID,
                    Map.of("rule", "missing actionContext " + name));
        }
        return value.toString();
    }

    @SuppressWarnings("unchecked")
    private List<String> orderNos(BusinessActionContext context) {
        Object value = context.getActionContext("orderNos");
        if (value instanceof List<?> list) {
            return new ArrayList<>((List<String>) list);
        }
        throw new OrderBusinessException(OrderErrorCode.ORDER_ITEM_INVALID,
                Map.of("rule", "missing actionContext orderNos"));
    }
}
