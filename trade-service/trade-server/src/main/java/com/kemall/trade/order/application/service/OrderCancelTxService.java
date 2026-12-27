package com.kemall.trade.order.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.trade.operation.domain.exception.OperationBusinessException;
import com.kemall.trade.operation.domain.exception.OperationErrorCode;
import com.kemall.trade.operation.domain.model.OperationStatus;
import com.kemall.trade.operation.domain.model.OperationTriggerType;
import com.kemall.trade.operation.domain.model.OrderOperation;
import com.kemall.trade.operation.domain.model.OrderOperationType;
import com.kemall.trade.operation.domain.repository.OrderOperationRepository;
import com.kemall.trade.operation.domain.service.OperationIdempotencyDomainService;
import com.kemall.trade.order.application.dto.CancelCommand;
import com.kemall.trade.order.application.dto.RefundResult;
import com.kemall.trade.order.domain.exception.OrderBusinessException;
import com.kemall.trade.order.domain.exception.OrderErrorCode;
import com.kemall.trade.order.domain.model.AfterSaleLock;
import com.kemall.trade.order.domain.model.CancelStatus;
import com.kemall.trade.order.domain.model.CancelTriggerSource;
import com.kemall.trade.order.domain.model.OrderStatus;
import com.kemall.trade.order.domain.model.OrderStatusLog;
import com.kemall.trade.order.domain.model.OrderPaymentRecord;
import com.kemall.trade.order.domain.model.PayStatus;
import com.kemall.trade.order.domain.model.PaymentRecordStatus;
import com.kemall.trade.order.domain.model.RefundOrder;
import com.kemall.trade.order.domain.model.RefundOrderItem;
import com.kemall.trade.order.domain.model.RefundType;
import com.kemall.trade.order.domain.model.TradeOrder;
import com.kemall.trade.order.domain.model.TradeOrderItem;
import com.kemall.trade.order.domain.repository.AfterSaleLockRepository;
import com.kemall.trade.order.domain.repository.OrderRepository;
import com.kemall.trade.order.domain.repository.OrderStatusLogRepository;
import com.kemall.trade.order.domain.repository.RefundOrderRepository;
import com.kemall.trade.order.domain.service.CancelEligibilityPolicy;
import com.kemall.trade.order.domain.service.RefundAmountCalculator;
import com.kemall.trade.ordergroup.domain.exception.OrderGroupBusinessException;
import com.kemall.trade.ordergroup.domain.exception.OrderGroupErrorCode;
import com.kemall.trade.ordergroup.domain.model.OrderGroupChildSnapshot;
import com.kemall.trade.ordergroup.domain.model.OrderGroupStatus;
import com.kemall.trade.ordergroup.domain.model.TradeOrderGroup;
import com.kemall.trade.ordergroup.domain.repository.OrderGroupRepository;
import com.kemall.trade.ordergroup.domain.service.OrderGroupCancelPolicy;
import com.kemall.trade.ordergroup.domain.service.OrderGroupStatusAggregator;
import com.kemall.trade.outbox.domain.model.OutboxMessage;
import com.kemall.trade.outbox.domain.repository.OutboxRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 取消/退款本地事务服务（只承载本地写库，RPC 一律在事务外由编排层执行）。
 *
 * <p>原因：Seata/DDL 实现约束 2 要求不跨 RPC 持有数据库事务；编排层按
 * “本地事务 A → RPC → 本地事务 B” 组织，本服务提供其中的本地事务片段。</p>
 */
@Service
@RequiredArgsConstructor
public class OrderCancelTxService {

    private final OrderRepository orderRepository;

    private final OrderGroupRepository orderGroupRepository;

    private final OrderOperationRepository operationRepository;

    private final OrderStatusLogRepository statusLogRepository;

    private final RefundOrderRepository refundOrderRepository;

    private final AfterSaleLockRepository afterSaleLockRepository;

    private final OutboxRepository outboxRepository;

    private final ObjectMapper objectMapper;

    /**
     * 子订单取消准备结果。
     */
    public record OrderCancelPrep(Long orderId, long shopId, boolean paid, long operationId,
                                  Long orderGroupId, boolean alreadyCancelling) {
    }

    /**
     * 组取消的子订单准备结果。
     */
    public record GroupChildPrep(String orderNo, long orderId, long shopId, boolean paid,
                                 long operationId, boolean alreadyCancelling) {
    }

    /**
     * 组取消准备结果。
     */
    public record GroupCancelPrep(Long groupId, String groupNo, List<GroupChildPrep> children) {
    }

    /**
     * 退款准备结果（含退款单业务身份，供 Pay RPC 回填）。
     */
    public record RefundPrep(Long orderId, long shopId, long operationId,
                             Long refundOrderId, String refundNo) {
    }

    /**
     * 退款单确保结果：created=true 表示本次新建（需要写退款请求事件，避免幂等重放重复投递）。
     */
    private record EnsuredRefund(RefundOrder refundOrder, boolean created) {
    }

    // ------------------------------------------------------------------
    // 子订单取消
    // ------------------------------------------------------------------

    /**
     * 本地事务 A：锁订单 → 资格预检 → 受理取消（→80）→ 操作记录（处理中）→ 状态日志。
     */
    @Transactional(rollbackFor = Exception.class)
    public OrderCancelPrep prepareOrderCancel(long tenantId, CancelCommand command,
                                              String requestHash, OrderOperation existing) {
        TradeOrder order = orderRepository.findByOrderNoForUpdate(tenantId, command.getTargetNo())
                .orElseThrow(() -> new OrderBusinessException(OrderErrorCode.ORDER_NOT_FOUND,
                        Map.of("orderNo", command.getTargetNo())));
        boolean alreadyCancelling = order.getStatus() == OrderStatus.CANCELLING;
        OrderStatus fromStatus = order.getStatus();
        if (!alreadyCancelling) {
            CancelEligibilityPolicy.assertCancellable(order);
            order.requestCancel(command.getSource(), command.getOperatorId(),
                    command.getReasonType(), command.getReason(), LocalDateTime.now());
        }
        if (order.getCancelStatus() == CancelStatus.REQUESTED) {
            order.markCancelProcessing();
        }
        orderRepository.update(order);

        OrderOperation operation = upsertShopOperation(existing, tenantId, order, command.getTargetNo(),
                OrderOperationType.CANCEL_ORDER, "OP-CANCEL-" + command.getTargetNo(),
                command.getIdempotencyKey(), requestHash, null, command);

        if (!alreadyCancelling) {
            statusLogRepository.append(OrderStatusLog.forOrder(tenantId, order.getShopId(), order.getId(),
                    fromStatus.code(), OrderStatus.CANCELLING.code(), operation.getId(),
                    command.getSource().code(), command.getOperatorId(), "受理取消申请"));
        }
        return new OrderCancelPrep(order.getId(), order.getShopId(),
                order.getAmount().paidAmount() > 0, operation.getId(),
                order.getOrderGroupId(), alreadyCancelling);
    }

    /**
     * 本地事务 B（未支付路径）：80 取消中 → 70 已关闭 + 操作成功 + 状态日志 + 组聚合。
     */
    @Transactional(rollbackFor = Exception.class)
    public void completeClosedAfterRelease(long tenantId, String orderNo, String idempotencyKey) {
        TradeOrder order = orderRepository.findByOrderNoForUpdate(tenantId, orderNo)
                .orElseThrow(() -> new OrderBusinessException(OrderErrorCode.ORDER_NOT_FOUND,
                        Map.of("orderNo", orderNo)));
        if (order.getStatus() == OrderStatus.CLOSED) {
            markOperationSuccess(tenantId, OrderOperationType.CANCEL_ORDER, idempotencyKey,
                    "CLOSED", "订单已关闭");
            return;
        }
        if (order.getStatus() != OrderStatus.CANCELLING) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_STATUS_INVALID,
                    Map.of("orderNo", orderNo, "status", String.valueOf(order.getStatus())));
        }
        order.confirmClosedAfterRelease(LocalDateTime.now());
        orderRepository.update(order);

        OrderOperation operation = findOperation(tenantId, OrderOperationType.CANCEL_ORDER, idempotencyKey);
        statusLogRepository.append(OrderStatusLog.forOrder(tenantId, order.getShopId(), order.getId(),
                OrderStatus.CANCELLING.code(), OrderStatus.CLOSED.code(), operation.getId(),
                operatorTypeOf(order.getCancelRequestedByType()), order.getCancelRequestedBy(),
                "未支付订单关闭，库存预占已释放"));
        markOperationSuccess(tenantId, OrderOperationType.CANCEL_ORDER, idempotencyKey,
                "CLOSED", "未支付订单关闭完成");
        aggregateGroupIfPresent(tenantId, order.getOrderGroupId());
        appendCancelledEvent(order, "未支付订单关闭，释放营销权益");
    }

    /**
     * 失败恢复：cancel_status → 4 异常待恢复，操作记录置可重试失败。
     */
    @Transactional(rollbackFor = Exception.class)
    public void markCancelFailed(long tenantId, OrderOperationType operationType, String idempotencyKey,
                                 String orderNo, String errorMessage) {
        if (orderNo != null) {
            orderRepository.findByOrderNoForUpdate(tenantId, orderNo).ifPresent(order -> {
                try {
                    order.markCancelFailed();
                    orderRepository.update(order);
                } catch (RuntimeException ignored) {
                    // 状态已不允许标记失败（可能已成功），保持原状
                }
            });
        }
        try {
            OrderOperation operation = findOperation(tenantId, operationType, idempotencyKey);
            if (operation.getOperationStatus() == OperationStatus.PROCESSING) {
                operation.markRetryableFailure("RETRYABLE_FAILURE", truncate(errorMessage));
                operationRepository.update(operation);
            }
        } catch (OrderBusinessException | OperationBusinessException ignored) {
            // 操作记录缺失或状态不允许，忽略
        }
    }

    // ------------------------------------------------------------------
    // 订单组取消
    // ------------------------------------------------------------------

    /**
     * 本地事务 A（组）：锁组 → 子订单按 id 升序全量预检（all-or-nothing）
     * → 组受理取消（→60）→ 各子订单受理取消（→80）→ 操作记录与状态日志。
     */
    @Transactional(rollbackFor = Exception.class)
    public GroupCancelPrep prepareGroupCancel(long tenantId, CancelCommand command,
                                              String requestHash, OrderOperation existing) {
        TradeOrderGroup group = orderGroupRepository.findByGroupNoForUpdate(tenantId, command.getTargetNo())
                .orElseThrow(() -> new OrderGroupBusinessException(OrderGroupErrorCode.GROUP_NOT_FOUND,
                        Map.of("groupNo", command.getTargetNo())));
        List<TradeOrder> children = orderRepository.findByGroupId(tenantId, group.getId())
                .stream().sorted(Comparator.comparing(TradeOrder::getId)).toList();
        if (children.isEmpty()) {
            throw new OrderGroupBusinessException(OrderGroupErrorCode.GROUP_CHILDREN_REQUIRED);
        }
        boolean scopeMismatch = children.stream()
                .anyMatch(c -> !Long.valueOf(tenantId).equals(c.getTenantId()));
        if (scopeMismatch) {
            throw new OrderGroupBusinessException(OrderGroupErrorCode.GROUP_CHILD_SCOPE_MISMATCH);
        }

        boolean alreadyCancelling = group.getStatus() == OrderGroupStatus.CANCELLING;
        OrderGroupStatus groupFromStatus = group.getStatus();
        if (!alreadyCancelling) {
            OrderGroupCancelPolicy.assertGroupCancellable(group);
            // all-or-nothing：任一子订单不可取消则整体拒绝
            OrderGroupCancelPolicy.assertAllChildrenCancellable(children.stream()
                    .map(c -> new OrderGroupChildSnapshot(c.getId(), c.getStatus(), c.getPayStatus(),
                            c.getCancelStatus(), c.getAmount()))
                    .toList());
            group.requestCancel(command.getSource(), command.getOperatorId(),
                    command.getReasonType(), command.getReason(), LocalDateTime.now());
        }
        if (group.getCancelStatus() == CancelStatus.REQUESTED) {
            group.markCancelProcessing();
        }
        orderGroupRepository.update(group);

        OrderOperation groupOperation = upsertGroupOperation(existing, tenantId, group,
                command.getIdempotencyKey(), requestHash, command);
        if (!alreadyCancelling) {
            statusLogRepository.append(OrderStatusLog.forGroup(tenantId, group.getId(),
                    groupFromStatus.code(), OrderGroupStatus.CANCELLING.code(),
                    groupOperation.getId(), command.getSource().code(), command.getOperatorId(),
                    "受理订单组取消申请"));
        }

        List<GroupChildPrep> preps = new ArrayList<>(children.size());
        for (TradeOrder child : children) {
            boolean childCancelling = child.getStatus() == OrderStatus.CANCELLING;
            if (!childCancelling) {
                child.requestCancel(command.getSource(), command.getOperatorId(),
                        command.getReasonType(), command.getReason(), LocalDateTime.now());
            }
            if (child.getCancelStatus() == CancelStatus.REQUESTED) {
                child.markCancelProcessing();
            }
            orderRepository.update(child);

            String childKey = childKey(command.getIdempotencyKey(), child.getOrderNo());
            // 重试场景复用既有子操作记录（uk_operation_idempotency 防重复插入）
            OrderOperation childExisting = operationRepository.findByIdempotencyKey(
                    tenantId, OrderOperationType.CANCEL_ORDER, childKey).orElse(null);
            OrderOperation childOperation = upsertShopOperation(childExisting, tenantId, child,
                    child.getOrderNo(), OrderOperationType.CANCEL_ORDER,
                    "OP-CANCEL-" + child.getOrderNo(), childKey, requestHash,
                    groupOperation.getId(), command);
            preps.add(new GroupChildPrep(child.getOrderNo(), child.getId(), child.getShopId(),
                    child.getAmount().paidAmount() > 0, childOperation.getId(), childCancelling));
        }
        return new GroupCancelPrep(group.getId(), group.getGroupNo(), preps);
    }

    /**
     * 本地事务 B（组）：按子订单状态聚合组状态（异步退款期间组保持 60 取消中，
     * 子订单退款成功事件推进到 70 已取消），组操作记录收尾。
     *
     * @return 聚合后的组状态码
     */
    @Transactional(rollbackFor = Exception.class)
    public int finishGroupCancel(long tenantId, String groupNo, String idempotencyKey) {
        TradeOrderGroup group = orderGroupRepository.findByGroupNoForUpdate(tenantId, groupNo)
                .orElseThrow(() -> new OrderGroupBusinessException(OrderGroupErrorCode.GROUP_NOT_FOUND,
                        Map.of("groupNo", groupNo)));
        List<TradeOrder> children = orderRepository.findByGroupId(tenantId, group.getId());
        if (group.getStatus() == OrderGroupStatus.CANCELLING && !children.isEmpty()) {
            List<OrderGroupChildSnapshot> snapshots = children.stream()
                    .map(c -> new OrderGroupChildSnapshot(c.getId(), c.getStatus(), c.getPayStatus(),
                            c.getCancelStatus(), c.getAmount()))
                    .toList();
            group.applyAggregation(OrderGroupStatusAggregator.aggregate(snapshots));
            orderGroupRepository.update(group);
        }
        OrderOperation operation = findOperation(tenantId, OrderOperationType.CANCEL_ORDER_GROUP, idempotencyKey);
        if (operation.getOperationStatus() != OperationStatus.SUCCESS) {
            operation.markSuccess(String.valueOf(group.getStatus().code()), "订单组取消已受理");
            operationRepository.update(operation);
        }
        statusLogRepository.append(OrderStatusLog.forGroup(tenantId, group.getId(),
                OrderGroupStatus.CANCELLING.code(), group.getStatus().code(), operation.getId(),
                operatorTypeOf(group.getCancelRequestedByType()), group.getCancelRequestedBy(),
                "订单组取消已受理，退款结果事件推进终态"));
        return group.getStatus().code();
    }

    // ------------------------------------------------------------------
    // 退款
    // ------------------------------------------------------------------

    /**
     * 退款准备（本地事务）：校验可退状态 + 创建退款单（2 退款处理中）+ 退款操作记录（处理中）。
     *
     * <p>退款单与操作记录同一事务落库；{@code uk_refund_idempotency} 兜底同键重复建单。</p>
     */
    @Transactional(rollbackFor = Exception.class)
    public RefundPrep prepareRefund(long tenantId, String orderNo, String idempotencyKey,
                                    String requestHash, CancelTriggerSource source, Long operatorId,
                                    OrderOperation existing,
                                    List<RefundAmountCalculator.LineResult> lines, boolean fullyRefunded,
                                    Integer reasonType, String reason, boolean skipInventoryCompensate) {
        TradeOrder order = orderRepository.findByOrderNoForUpdate(tenantId, orderNo)
                .orElseThrow(() -> new OrderBusinessException(OrderErrorCode.ORDER_NOT_FOUND,
                        Map.of("orderNo", orderNo)));
        if (order.getStatus() != OrderStatus.PAID && order.getStatus() != OrderStatus.FULFILLING) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_STATUS_INVALID,
                    Map.of("orderNo", orderNo, "status", String.valueOf(order.getStatus()),
                            "phase", "refund"));
        }
        if (order.remainingRefundable() <= 0) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_REFUND_AMOUNT_EXCEEDED,
                    Map.of("orderNo", orderNo, "remainingRefundable", 0));
        }
        OrderOperation operation;
        if (existing != null) {
            restartIfNeeded(existing);
            operation = existing;
        } else {
            operation = OrderOperation.start(IdWorker.getId(), tenantId, order.getShopId(), order.getId(),
                    null, "OP-REFUND-" + orderNo, OrderOperationType.SHOP_OTHER,
                    triggerTypeOf(source), idempotencyKey, requestHash, null,
                    source.code(), operatorId);
            operationRepository.save(operation);
        }
        EnsuredRefund ensured = ensureRefundOrder(tenantId, order, idempotencyKey, requestHash,
                fullyRefunded ? RefundType.FULL : RefundType.PARTIAL, reasonType, reason,
                skipInventoryCompensate, idempotencyKey, lines);
        RefundOrder refundOrder = ensured.refundOrder();
        // 退款请求事件（与退款单同一事务）：本轮只受理，pay-service 消费后执行退款
        appendRefundRequestEvent(order, refundOrder, ensured.created());
        // 售后退款：售后占用接替为退款处理中（仅首次建单，幂等重放不重复搬运）
        if (existing == null && settleAfterSaleLock(tenantId, order, idempotencyKey, lines)) {
            orderRepository.updateItemsRefundState(order);
        }
        return new RefundPrep(order.getId(), order.getShopId(), operation.getId(),
                refundOrder.getId(), refundOrder.getRefundNo());
    }

    /**
     * 取消流程内的全额退款建单（本地事务）：幂等键 = {@code CANCEL-REFUND:{cancelKey}}。
     */
    @Transactional(rollbackFor = Exception.class)
    public RefundPrep prepareCancellationRefund(long tenantId, String orderNo, String cancelKey,
                                                Integer reasonType, String reason,
                                                List<RefundAmountCalculator.LineResult> lines) {
        TradeOrder order = orderRepository.findByOrderNoForUpdate(tenantId, orderNo)
                .orElseThrow(() -> new OrderBusinessException(OrderErrorCode.ORDER_NOT_FOUND,
                        Map.of("orderNo", orderNo)));
        String refundKey = "CANCEL-REFUND:" + cancelKey;
        if (refundKey.length() > 128) {
            // 幂等键列上限 128：超长时以摘要收敛，保持同一取消请求稳定映射
            refundKey = "CANCEL-REFUND:" + OperationIdempotencyDomainService.hashRequest(cancelKey);
        }
        String requestHash = OperationIdempotencyDomainService.hashRequest(orderNo + "|" + cancelKey);
        EnsuredRefund ensured = ensureRefundOrder(tenantId, order, refundKey, requestHash,
                RefundType.CANCEL, reasonType, reason, false, cancelKey, lines);
        RefundOrder refundOrder = ensured.refundOrder();
        // 退款请求事件（与退款单同一事务）：本轮只受理，pay-service 消费后执行退款
        appendRefundRequestEvent(order, refundOrder, ensured.created());
        return new RefundPrep(order.getId(), order.getShopId(), 0L,
                refundOrder.getId(), refundOrder.getRefundNo());
    }

    /**
     * 退款结果落库（本地事务）：明细退款 + 支付记录退款 + 订单金额累计 + 退款单成功回写；
     * 退满时完成取消终态（→60）。同一退款单号重复落库幂等跳过。
     */
    @Transactional(rollbackFor = Exception.class)
    public RefundResult applyRefundResult(long tenantId, String orderNo,
                                          List<RefundAmountCalculator.LineResult> lines,
                                          String refundNo, long refundAmount, boolean completeCancel,
                                          OrderOperationType operationType, String operationKey,
                                          CancelTriggerSource source, Long operatorId,
                                          Integer reasonType, String reason, Long refundOrderId) {
        TradeOrder order = orderRepository.findByOrderNoForUpdate(tenantId, orderNo)
                .orElseThrow(() -> new OrderBusinessException(OrderErrorCode.ORDER_NOT_FOUND,
                        Map.of("orderNo", orderNo)));
        // 退款落库幂等：操作记录已 SUCCESS 即视为已落库（refund_order 幂等由退款子域承担）
        boolean alreadyApplied = operationRepository
                .findByIdempotencyKey(tenantId, operationType, operationKey)
                .map(op -> op.getOperationStatus() == OperationStatus.SUCCESS)
                .orElse(false);

        if (!alreadyApplied) {
            OrderStatus fromStatus = order.getStatus();
            for (RefundAmountCalculator.LineResult line : lines) {
                TradeOrderItem item = (order.getItems() == null ? List.<TradeOrderItem>of() : order.getItems())
                        .stream()
                        .filter(i -> i.getSkuId().equals(line.skuId()))
                        .findFirst()
                        .orElseThrow(() -> new OrderBusinessException(OrderErrorCode.ORDER_ITEM_INVALID,
                                Map.of("skuId", String.valueOf(line.skuId()))));
                item.applyRefund(line.quantity(), line.amount());
            }
            OrderPaymentRecord paymentRecord = latestRefundablePaymentRecord(order);
            if (paymentRecord.getPaymentStatus() == PaymentRecordStatus.SUCCESS) {
                paymentRecord.startRefund();
            }
            paymentRecord.applyRefund(refundAmount);
            order.applyRefundAmount(refundAmount);

            if (completeCancel) {
                if (order.getStatus() != OrderStatus.CANCELLING) {
                    CancelEligibilityPolicy.assertCancellable(order);
                    order.requestCancel(source, operatorId, reasonType, reason, LocalDateTime.now());
                    order.markCancelProcessing();
                }
                order.confirmCancelledAfterRefund(LocalDateTime.now());
            }
            orderRepository.update(order);

            statusLogRepository.append(OrderStatusLog.forOrder(tenantId, order.getShopId(), order.getId(),
                    fromStatus.code(), order.getStatus().code(),
                    findOperation(tenantId, operationType, operationKey).getId(),
                    operatorTypeOf(source), operatorId,
                    completeCancel ? "退款完成，订单取消" : "部分退款完成"));
        }

        markOperationSuccess(tenantId, operationType, operationKey, refundNo,
                String.valueOf(refundAmount));
        markRefundOrderSuccess(refundOrderId, refundNo);
        aggregateGroupIfPresent(tenantId, order.getOrderGroupId());
        appendRefundStatusEvent(order, refundOrderId, refundNo, 3, refundAmount,
                order.isFullyRefunded());
        if (completeCancel) {
            appendCancelledEvent(order, reason == null ? "退款完成订单取消，释放营销权益" : reason);
        }

        TradeOrder latest = orderRepository.findByOrderNo(tenantId, orderNo).orElse(order);
        return RefundResult.builder()
                .orderNo(orderNo)
                .refundNo(refundNo)
                .refundOrderId(refundOrderId)
                .refundAmount(refundAmount)
                .totalRefundedAmount(latest.getAmount().refundedAmount())
                .fullyRefunded(latest.isFullyRefunded())
                .status(latest.getStatus().code())
                .build();
    }

    /**
     * 售后占用量结算（退款发起时一次性）。
     *
     * <p>审核通过数量从「售后占用」接替到「退款处理中」，未通过部分的占用直接
     * 释放（审核已终结，不会再退）。接替后 `可售后余量` 不变，避免原先
     * locked 与 refunded 双重扣减导致的少退。</p>
     *
     * <p>仅在首次建立退款单时调用（existing == null），幂等重放不重复搬运；
     * 非售后退款（退款幂等键无售后单号）直接跳过。</p>
     *
     * @return true = 有明细变动，需要回写退款状态列
     */
    private boolean settleAfterSaleLock(long tenantId, TradeOrder order, String refundKey,
                                        List<RefundAmountCalculator.LineResult> lines) {
        String aftersaleNo = aftersaleNoOfRefundKey(refundKey);
        if (aftersaleNo == null) {
            return false;
        }
        List<AfterSaleLock> locks = afterSaleLockRepository.findByAftersaleNo(tenantId, aftersaleNo);
        if (locks.isEmpty()) {
            return false;
        }
        Map<Long, RefundAmountCalculator.LineResult> lineBySkuId = new LinkedHashMap<>();
        for (RefundAmountCalculator.LineResult line : lines) {
            lineBySkuId.putIfAbsent(line.skuId(), line);
        }
        Map<Long, TradeOrderItem> itemsById = order.getItems().stream()
                .collect(Collectors.toMap(TradeOrderItem::getId, Function.identity()));
        LocalDateTime now = LocalDateTime.now();
        boolean changed = false;
        // 明细按 order_item_id 升序处理，防死锁约定
        for (AfterSaleLock lock : locks.stream()
                .filter(AfterSaleLock::isLocked)
                .sorted(Comparator.comparing(AfterSaleLock::getOrderItemId))
                .toList()) {
            TradeOrderItem item = itemsById.get(lock.getOrderItemId());
            if (item == null) {
                continue;
            }
            RefundAmountCalculator.LineResult line = lineBySkuId.get(item.getSkuId());
            if (line != null && line.quantity() > 0) {
                item.moveAfterSaleToRefunding(line.quantity(), line.amount());
            }
            // 未通过部分的占用直接释放
            long remain = item.getAfterSaleLockedQuantity() == null ? 0L
                    : item.getAfterSaleLockedQuantity();
            if (remain > 0) {
                item.releaseAfterSale(remain);
            }
            lock.markReleased(now);
            afterSaleLockRepository.update(lock);
            changed = true;
        }
        return changed;
    }

    /**
     * 从退款幂等键解析售后单号（{@code AFTERSALE-REFUND:{aftersaleNo}}），非售后键返回 null。
     */
    private String aftersaleNoOfRefundKey(String refundKey) {
        if (refundKey == null) {
            return null;
        }
        String prefix = "AFTERSALE-REFUND:";
        if (!refundKey.startsWith(prefix)) {
            return null;
        }
        String aftersaleNo = refundKey.substring(prefix.length()).trim();
        return aftersaleNo.isEmpty() ? null : aftersaleNo;
    }

    /**
     * 退款失败回写：退款单 → 4 退款失败（幂等，已成功/已终态跳过）。
     */
    @Transactional(rollbackFor = Exception.class)
    public void markRefundFailed(Long refundOrderId, String reason) {
        if (refundOrderId == null) {
            return;
        }
        refundOrderRepository.findByIdForUpdate(refundOrderId).ifPresent(refundOrder -> {
            if (refundOrder.isSuccess() || refundOrder.isTerminalFailed()) {
                return;
            }
            refundOrder.markFailed(truncate(reason), LocalDateTime.now());
            refundOrderRepository.update(refundOrder);
            appendRefundStatusEvent(refundOrder.getTenantId(), refundOrder.getShopId(),
                    refundOrder.getOrderId(), refundOrderId, refundOrder.getRefundNo(), 4,
                    refundOrder.getRefundAmount(), false);
        });
    }

    /**
     * 退款状态变化事件（Outbox 同一事务写入，aftersale-service 消费推进售后退款进度）。
     */
    private void appendRefundStatusEvent(TradeOrder order, Long refundOrderId, String refundNo,
                                         int refundStatus, long refundAmount, boolean fullyRefunded) {
        appendRefundStatusEvent(order.getTenantId(), order.getShopId(), order.getId(), refundOrderId,
                refundNo, refundStatus, refundAmount, fullyRefunded);
    }

    private void appendRefundStatusEvent(long tenantId, long shopId, Long orderId, Long refundOrderId,
                                         String refundNo, int refundStatus, long refundAmount,
                                         boolean fullyRefunded) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("tenantId", tenantId);
        payload.put("shopId", shopId);
        payload.put("orderId", orderId);
        payload.put("refundOrderId", refundOrderId);
        payload.put("refundNo", refundNo);
        payload.put("refundStatus", refundStatus);
        payload.put("refundAmount", refundAmount);
        payload.put("fullyRefunded", fullyRefunded);
        payload.put("occurredAtMillis", LocalDateTime.now()
                .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli());
        try {
            outboxRepository.save(OutboxMessage.refundStatusChanged(
                    OutboxMessage.refundStatusChangedEventId(refundNo, refundStatus),
                    tenantId, shopId, refundOrderId, objectMapper.writeValueAsString(payload)));
        } catch (JsonProcessingException e) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_REFUND_RPC_FAILED,
                    Map.of("rule", "refund event serialize failed", "refundNo", String.valueOf(refundNo)));
        }
    }

    /**
     * 无需退款即可完成取消（已退满或无可退金额时）：→ 60 已取消。
     */
    @Transactional(rollbackFor = Exception.class)
    public void completeCancelledWithoutRefund(long tenantId, String orderNo, String cancelKey,
                                               CancelTriggerSource source, Long operatorId,
                                               Integer reasonType, String reason) {
        TradeOrder order = orderRepository.findByOrderNoForUpdate(tenantId, orderNo)
                .orElseThrow(() -> new OrderBusinessException(OrderErrorCode.ORDER_NOT_FOUND,
                        Map.of("orderNo", orderNo)));
        if (order.getStatus() == OrderStatus.CANCELLED) {
            markOperationSuccess(tenantId, OrderOperationType.CANCEL_ORDER, cancelKey,
                    "CANCELLED", "订单已取消");
            return;
        }
        if (order.getStatus() != OrderStatus.CANCELLING) {
            CancelEligibilityPolicy.assertCancellable(order);
            order.requestCancel(source, operatorId, reasonType, reason, LocalDateTime.now());
            order.markCancelProcessing();
        }
        order.confirmCancelledAfterRefund(LocalDateTime.now());
        orderRepository.update(order);
        markOperationSuccess(tenantId, OrderOperationType.CANCEL_ORDER, cancelKey,
                "CANCELLED", "订单取消完成");
        aggregateGroupIfPresent(tenantId, order.getOrderGroupId());
        appendCancelledEvent(order, reason == null ? "订单取消，释放营销权益" : reason);
    }

    /**
     * 订单取消事件（marketing-service 消费后释放营销权益锁定），与终态迁移同一本地事务。
     */
    private void appendCancelledEvent(TradeOrder order, String reason) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("tenantId", order.getTenantId());
        payload.put("shopId", order.getShopId());
        payload.put("orderId", order.getId());
        payload.put("orderNo", order.getOrderNo());
        // 营销权益释放按订单组号定位锁定券；独立订单的营销组号即订单号
        payload.put("orderGroupNo", resolveMarketingOrderGroupNo(order));
        payload.put("reason", reason);
        payload.put("occurredAtMillis", LocalDateTime.now()
                .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli());
        try {
            outboxRepository.save(OutboxMessage.orderCancelled(
                    OutboxMessage.orderCancelledEventId(order.getOrderNo()),
                    order.getTenantId(), order.getShopId(), order.getId(),
                    objectMapper.writeValueAsString(payload)));
        } catch (JsonProcessingException e) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_STATUS_INVALID,
                    Map.of("rule", "order cancelled event serialize failed",
                            "orderNo", String.valueOf(order.getOrderNo())));
        }
    }

    /**
     * 解析营销订单组号：订单组取组号，独立订单取订单号（与结算试算时提交的组号一致）。
     */
    private String resolveMarketingOrderGroupNo(TradeOrder order) {
        if (order.getOrderGroupId() == null) {
            return order.getOrderNo();
        }
        return orderGroupRepository.findById(order.getTenantId(), order.getOrderGroupId())
                .map(TradeOrderGroup::getGroupNo)
                .orElse(order.getOrderNo());
    }

    // ------------------------------------------------------------------
    // 内部
    // ------------------------------------------------------------------

    /**
     * 取最近一次可退款的支付记录（成功/退款中/部分退款）。
     */
    private OrderPaymentRecord latestRefundablePaymentRecord(TradeOrder order) {
        List<OrderPaymentRecord> records = order.getPaymentRecords() == null
                ? List.of() : order.getPaymentRecords();
        return records.stream()
                .filter(OrderPaymentRecord::isRefundable)
                .max(Comparator.comparingInt(r -> r.getPaymentAttemptNo() == null ? 0 : r.getPaymentAttemptNo()))
                .orElseThrow(() -> new OrderBusinessException(OrderErrorCode.ORDER_PAYMENT_RECORD_INVALID,
                        Map.of("orderNo", String.valueOf(order.getOrderNo()))));
    }

    /**
     * 确保退款单存在（同幂等键幂等）：已存在则复用，终态失败拒绝（须以新请求重试）。
     */
    private EnsuredRefund ensureRefundOrder(long tenantId, TradeOrder order, String idempotencyKey,
                                            String requestHash, RefundType refundType,
                                            Integer reasonType, String reason,
                                            boolean skipInventoryCompensate, String operationKey,
                                            List<RefundAmountCalculator.LineResult> lines) {
        RefundOrder existing = refundOrderRepository.findByIdempotencyKey(tenantId, idempotencyKey)
                .orElse(null);
        if (existing != null) {
            if (existing.isTerminalFailed()) {
                throw new OrderBusinessException(OrderErrorCode.ORDER_REFUND_STATUS_INVALID,
                        Map.of("refundNo", existing.getRefundNo(), "status", existing.getStatus().code()));
            }
            return new EnsuredRefund(existing, false);
        }
        OrderPaymentRecord paymentRecord = latestRefundablePaymentRecord(order);
        long amount = lines.stream().mapToLong(RefundAmountCalculator.LineResult::amount).sum();
        RefundOrder refundOrder = RefundOrder.start(IdWorker.getId(), tenantId, order.getShopId(),
                order.getId(), paymentRecord.getId(), "RF" + IdWorker.getId(), order.getUserId(),
                refundType, amount, order.getCurrency(), reasonType, reason, skipInventoryCompensate,
                operationKey, requestHash, idempotencyKey, LocalDateTime.now());
        for (RefundAmountCalculator.LineResult line : lines) {
            TradeOrderItem item = findOrderItem(order, line.skuId());
            long unitPrice = item.getUnitPrice() == null ? 0L : item.getUnitPrice();
            refundOrder.addItem(RefundOrderItem.create(IdWorker.getId(), tenantId, order.getShopId(),
                    order.getId(), item.getId(), item.getSkuId(), item.getProductName(),
                    item.getSkuName(), line.quantity(), unitPrice, line.amount()));
        }
        refundOrderRepository.save(refundOrder);
        return new EnsuredRefund(refundOrder, true);
    }

    /**
     * 退款请求事件（与退款单同一本地事务写入，uk_outbox_event_id 防重）。
     *
     * <p>pay-service 消费后执行退款；退款结果经 {@code pay-order-refund-result} 回传，
     * 由 {@code PayRefundResultConsumer} 落库并推进订单/取消终态。</p>
     *
     * @param append 是否写入（幂等重放/续跑时为 false，避免重复事件）
     */
    private void appendRefundRequestEvent(TradeOrder order, RefundOrder refundOrder, boolean append) {
        if (!append) {
            return;
        }        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("tenantId", refundOrder.getTenantId());
        payload.put("shopId", refundOrder.getShopId());
        payload.put("orderId", refundOrder.getOrderId());
        payload.put("orderNo", order.getOrderNo());
        payload.put("paymentNo", paymentNoOf(order, refundOrder));
        payload.put("tradeRefundOrderId", refundOrder.getId());
        payload.put("tradeRefundNo", refundOrder.getRefundNo());
        payload.put("refundAmount", refundOrder.getRefundAmount());
        payload.put("currency", refundOrder.getCurrency());
        payload.put("reason", refundOrder.getReason());
        payload.put("idempotencyKey", refundOrder.getIdempotencyKey());
        payload.put("occurredAtMillis", LocalDateTime.now()
                .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli());
        try {
            outboxRepository.save(OutboxMessage.refundRequested(
                    OutboxMessage.refundRequestedEventId(refundOrder.getRefundNo()),
                    refundOrder.getTenantId(), refundOrder.getShopId(), refundOrder.getId(),
                    objectMapper.writeValueAsString(payload)));
        } catch (JsonProcessingException e) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_REFUND_RPC_FAILED,
                    Map.of("rule", "refund request event serialize failed",
                            "refundNo", String.valueOf(refundOrder.getRefundNo())));
        }
    }

    /**
     * 取退款单对应的支付单号（优先按支付记录 ID 精确匹配，缺失时回退最近可退款记录）。
     */
    private String paymentNoOf(TradeOrder order, RefundOrder refundOrder) {
        List<OrderPaymentRecord> records = order.getPaymentRecords() == null
                ? List.of() : order.getPaymentRecords();
        return records.stream()
                .filter(record -> Objects.equals(record.getId(), refundOrder.getOrderPaymentRecordId()))
                .map(OrderPaymentRecord::getPaymentNo)
                .filter(paymentNo -> paymentNo != null && !paymentNo.isBlank())
                .findFirst()
                .orElseGet(() -> latestRefundablePaymentRecord(order).getPaymentNo());
    }

    private TradeOrderItem findOrderItem(TradeOrder order, Long skuId) {
        return (order.getItems() == null ? List.<TradeOrderItem>of() : order.getItems()).stream()
                .filter(i -> i.getSkuId().equals(skuId))
                .findFirst()
                .orElseThrow(() -> new OrderBusinessException(OrderErrorCode.ORDER_ITEM_INVALID,
                        Map.of("skuId", String.valueOf(skuId))));
    }

    /**
     * 退款单成功回写（幂等）：2 处理中 → 3 退款成功 + pay_refund_no。
     */
    private void markRefundOrderSuccess(Long refundOrderId, String payRefundNo) {
        if (refundOrderId == null) {
            return;
        }
        refundOrderRepository.findByIdForUpdate(refundOrderId).ifPresent(refundOrder -> {
            if (refundOrder.isSuccess()) {
                return;
            }
            refundOrder.markSuccess(payRefundNo, LocalDateTime.now());
            refundOrderRepository.update(refundOrder);
        });
    }

    private OrderOperation upsertShopOperation(OrderOperation existing, long tenantId, TradeOrder order,
                                               String orderNo, OrderOperationType type, String operationNo,
                                               String idempotencyKey, String requestHash,
                                               Long parentOperationId, CancelCommand command) {
        if (existing != null) {
            restartIfNeeded(existing);
            return existing;
        }
        OrderOperation operation = OrderOperation.start(IdWorker.getId(), tenantId, order.getShopId(),
                order.getId(), null, operationNo, type, triggerTypeOf(command.getSource()),
                idempotencyKey, requestHash, parentOperationId,
                command.getSource().code(), command.getOperatorId());
        operationRepository.save(operation);
        return operation;
    }

    private OrderOperation upsertGroupOperation(OrderOperation existing, long tenantId, TradeOrderGroup group,
                                                String idempotencyKey, String requestHash,
                                                CancelCommand command) {
        if (existing != null) {
            restartIfNeeded(existing);
            return existing;
        }
        OrderOperation operation = OrderOperation.start(IdWorker.getId(), tenantId, 0L,
                null, group.getId(), "OP-CANCEL-GROUP-" + group.getGroupNo(),
                OrderOperationType.CANCEL_ORDER_GROUP, triggerTypeOf(command.getSource()),
                idempotencyKey, requestHash, null, command.getSource().code(), command.getOperatorId());
        operationRepository.save(operation);
        return operation;
    }

    private void restartIfNeeded(OrderOperation operation) {
        if (operation.getOperationStatus() == OperationStatus.RETRYABLE_FAILURE) {
            operation.restartForRetry();
            operationRepository.update(operation);
        }
    }

    private OrderOperation findOperation(long tenantId, OrderOperationType type, String idempotencyKey) {
        return operationRepository.findByIdempotencyKey(tenantId, type, idempotencyKey)
                .orElseThrow(() -> new OrderBusinessException(OrderErrorCode.ORDER_NOT_FOUND,
                        Map.of("rule", "operation missing", "idempotencyKey", idempotencyKey)));
    }

    private void markOperationSuccess(long tenantId, OrderOperationType type, String idempotencyKey,
                                      String resultCode, String resultMessage) {
        OrderOperation operation = findOperation(tenantId, type, idempotencyKey);
        if (operation.getOperationStatus() != OperationStatus.SUCCESS) {
            operation.markSuccess(resultCode, resultMessage);
            operationRepository.update(operation);
        }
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

    private static OperationTriggerType triggerTypeOf(CancelTriggerSource source) {
        return switch (source) {
            case CONSUMER -> OperationTriggerType.USER;
            case SHOP_MEMBER -> OperationTriggerType.MERCHANT;
            case PLATFORM_OPERATOR -> OperationTriggerType.PLATFORM;
            case SYSTEM -> OperationTriggerType.SYSTEM_TIMEOUT;
        };
    }

    private static int operatorTypeOf(CancelTriggerSource source) {
        return source == null ? CancelTriggerSource.SYSTEM.code() : source.code();
    }

    private static String childKey(String groupKey, String orderNo) {
        return groupKey + ":" + orderNo;
    }

    private static String truncate(String message) {
        if (message == null) {
            return null;
        }
        return message.length() > 500 ? message.substring(0, 500) : message;
    }
}
