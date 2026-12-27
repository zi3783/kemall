package com.kemall.trade.order.application.service;

import com.kemall.pay.api.rpc.dto.PayCloseRpcResult;
import com.kemall.pay.api.rpc.dto.PaymentRpcInfo;
import com.kemall.trade.operation.domain.exception.OperationBusinessException;
import com.kemall.trade.operation.domain.exception.OperationErrorCode;
import com.kemall.trade.operation.domain.model.OrderOperation;
import com.kemall.trade.operation.domain.model.OrderOperationType;
import com.kemall.trade.operation.domain.model.ReplayDecision;
import com.kemall.trade.operation.domain.repository.OrderOperationRepository;
import com.kemall.trade.operation.domain.service.OperationIdempotencyDomainService;
import com.kemall.trade.order.application.dto.CancelCommand;
import com.kemall.trade.order.application.dto.CancelResult;
import com.kemall.trade.order.application.dto.CancelScope;
import com.kemall.trade.order.domain.exception.OrderBusinessException;
import com.kemall.trade.order.domain.exception.OrderErrorCode;
import com.kemall.trade.order.domain.gateway.InventoryReservationGateway;
import com.kemall.trade.order.domain.gateway.PayGateway;
import com.kemall.trade.order.domain.model.CancelTriggerSource;
import com.kemall.trade.order.domain.model.OrderPaymentRecord;
import com.kemall.trade.order.domain.model.OrderReservationStatus;
import com.kemall.trade.order.domain.model.OrderStatus;
import com.kemall.trade.order.domain.model.PaymentRecordStatus;
import com.kemall.trade.order.domain.model.TradeOrder;
import com.kemall.trade.order.domain.repository.OrderRepository;
import com.kemall.trade.ordergroup.domain.exception.OrderGroupBusinessException;
import com.kemall.trade.ordergroup.domain.exception.OrderGroupErrorCode;
import com.kemall.trade.ordergroup.domain.model.OrderGroupStatus;
import com.kemall.trade.ordergroup.domain.model.TradeOrderGroup;
import com.kemall.trade.ordergroup.domain.repository.OrderGroupRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 统一取消引擎：用户取消 / 店铺取消 / 平台取消 / 系统超时共用同一流程。
 *
 * <p>流程（RPC 一律在本地事务之外，DDL 实现约束 2）：</p>
 * <pre>
 * Step1 幂等预检（CANCEL_ORDER / CANCEL_ORDER_GROUP + 幂等键 + 请求哈希）
 * Step2 本地事务 A：锁订单 → 资格预检 → 受理取消（→80）→ 操作记录 + 状态日志
 * Step3 未支付：关闭支付单（若已创建）→ 复核未支付 → 释放预占 → 本地事务 B（→70）
 *       已支付：全额退款（SKU 维度全量）→ 退款成功后独立库存补偿 → 本地事务 B（→60）
 * Step4 任一步失败：cancel_status=4 异常待恢复 + 操作记录可重试失败；同幂等键重试继续推进
 * </pre>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CancellationApplicationService {

    private final OrderRepository orderRepository;

    private final OrderOperationRepository operationRepository;

    private final OrderCancelTxService txService;

    private final RefundAppService refundAppService;

    private final PayGateway payGateway;

    private final InventoryReservationGateway inventoryReservationGateway;

    private final OrderGroupRepository orderGroupRepository;

    /**
     * 统一取消入口。
     */
    public CancelResult cancel(CancelCommand command) {
        if (command.getScope() == null) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_ITEM_INVALID,
                    Map.of("rule", "cancel scope required"));
        }
        if (command.getIdempotencyKey() == null || command.getIdempotencyKey().isBlank()) {
            throw new OperationBusinessException(OperationErrorCode.OPERATION_HASH_INVALID,
                    Map.of("rule", "Idempotency-Key required"));
        }
        return switch (command.getScope()) {
            case ORDER -> cancelOrder(command);
            case GROUP -> cancelGroup(command);
        };
    }

    /**
     * 系统超时关闭（由超时事件消费者调用）。
     */
    public boolean closeByTimeout(long tenantId, String orderNo) {
        cancel(CancelCommand.builder()
                .scope(CancelScope.ORDER)
                .tenantId(tenantId)
                .targetNo(orderNo)
                .source(CancelTriggerSource.SYSTEM)
                .reasonType(1)
                .reason("支付超时，系统自动关闭")
                .idempotencyKey("TIMEOUT:" + orderNo)
                .build());
        return true;
    }

    // ------------------------------------------------------------------
    // 子订单取消
    // ------------------------------------------------------------------

    private CancelResult cancelOrder(CancelCommand command) {
        long tenantId = requireTenant(command.getTenantId());
        String orderNo = requireText(command.getTargetNo(), "orderNo");
        String key = command.getIdempotencyKey();
        String requestHash = OperationIdempotencyDomainService.hashRequest(
                OperationIdempotencyDomainService.normalizeRequest(command));

        orderRepository.findByOrderNo(tenantId, orderNo)
                .orElseThrow(() -> new OrderBusinessException(OrderErrorCode.ORDER_NOT_FOUND,
                        Map.of("orderNo", orderNo)));
        assertOrderPermission(tenantId, orderNo, command);
        OrderOperation existing = operationRepository.findByIdempotencyKey(tenantId,
                OrderOperationType.CANCEL_ORDER, key).orElse(null);
        ReplayDecision decision = OperationIdempotencyDomainService.decideReplay(existing, requestHash);
        switch (decision) {
            case RETURN_SUCCESS_RESULT -> {
                return replayOrderResult(tenantId, orderNo);
            }
            case THROW_RECORDED_REJECTION ->
                    throw new OperationBusinessException(OperationErrorCode.OPERATION_REJECTED_DUPLICATE);
            case THROW_MANUAL_REQUIRED ->
                    throw new OperationBusinessException(OperationErrorCode.OPERATION_MANUAL_REQUIRED);
            default -> {
                // EXECUTE_NEW / RETRY_EXECUTION：继续推进
            }
        }

        OrderCancelTxService.OrderCancelPrep prep;
        try {
            prep = txService.prepareOrderCancel(tenantId, command, requestHash, existing);
        } catch (RuntimeException e) {
            markFailedQuietly(tenantId, OrderOperationType.CANCEL_ORDER, key, orderNo, e);
            throw e;
        }

        try {
            if (prep.paid()) {
                // 已支付：仅受理退款（异步），订单停留 80 取消中，退款成功事件到达后推进 60 已取消
                refundAppService.refundForCancellation(command, orderNo, key);
                return CancelResult.builder().orderNo(orderNo).status(80).build();
            }
            closePaymentIfAny(tenantId, orderNo, command.getReasonType());
            releaseIfReserved(tenantId, orderNo, prep.shopId());
            txService.completeClosedAfterRelease(tenantId, orderNo, key);
            return CancelResult.builder().orderNo(orderNo).status(70).build();
        } catch (RuntimeException e) {
            markFailedQuietly(tenantId, OrderOperationType.CANCEL_ORDER, key, orderNo, e);
            throw e;
        }
    }

    // ------------------------------------------------------------------
    // 订单组取消
    // ------------------------------------------------------------------

    private CancelResult cancelGroup(CancelCommand command) {
        long tenantId = requireTenant(command.getTenantId());
        String groupNo = requireText(command.getTargetNo(), "groupNo");
        String key = command.getIdempotencyKey();
        String requestHash = OperationIdempotencyDomainService.hashRequest(
                OperationIdempotencyDomainService.normalizeRequest(command));

        assertGroupPermission(tenantId, groupNo, command);

        OrderOperation existing = operationRepository.findByIdempotencyKey(tenantId,
                OrderOperationType.CANCEL_ORDER_GROUP, key).orElse(null);
        ReplayDecision decision = OperationIdempotencyDomainService.decideReplay(existing, requestHash);
        switch (decision) {
            case RETURN_SUCCESS_RESULT -> {
                return replayGroupResult(tenantId, groupNo);
            }
            case THROW_RECORDED_REJECTION ->
                    throw new OperationBusinessException(OperationErrorCode.OPERATION_REJECTED_DUPLICATE);
            case THROW_MANUAL_REQUIRED ->
                    throw new OperationBusinessException(OperationErrorCode.OPERATION_MANUAL_REQUIRED);
            default -> {
                // 继续推进
            }
        }

        OrderCancelTxService.GroupCancelPrep prep = txService.prepareGroupCancel(
                tenantId, command, requestHash, existing);

        int success = 0;
        for (OrderCancelTxService.GroupChildPrep child : prep.children()) {
            String childKey = key + ":" + child.orderNo();
            try {
                if (child.paid()) {
                    refundAppService.refundForCancellation(command, child.orderNo(), childKey);
                } else {
                    closePaymentIfAny(tenantId, child.orderNo(), command.getReasonType());
                    releaseIfReserved(tenantId, child.orderNo(), child.shopId());
                    txService.completeClosedAfterRelease(tenantId, child.orderNo(), childKey);
                }
                success++;
            } catch (RuntimeException e) {
                log.warn("[TRACE][CANCEL] 组取消子订单失败 groupNo={} orderNo={}: {}",
                        groupNo, child.orderNo(), e.getMessage());
                markFailedQuietly(tenantId, OrderOperationType.CANCEL_ORDER, childKey,
                        child.orderNo(), e);
            }
        }
        boolean allAccepted = success == prep.children().size();
        int groupStatus = txService.finishGroupCancel(tenantId, groupNo, key);

        if (success == 0 && !prep.children().isEmpty()) {
            throw new OrderGroupBusinessException(OrderGroupErrorCode.GROUP_CANCEL_PARTIAL_FAILED,
                    Map.of("groupNo", groupNo, "children", prep.children().size()));
        }
        return CancelResult.builder()
                .groupNo(groupNo)
                .groupStatus(groupStatus)
                .partial(!allAccepted)
                .cancelledCount(success)
                .build();
    }

    // ------------------------------------------------------------------
    // 分支步骤
    // ------------------------------------------------------------------

    /**
     * 关闭支付单（若已创建或处于创建中），按支付记录的占位/已创建状态分派：
     * <ul>
     *   <li>8 支付单创建中：无支付单号，按订单号关闭。Pay 侧用同一订单号登记关闭意图并返回
     *       CLOSED（已存在并关闭）或 REGISTERED（尚未创建，创建路径会把支付单直接创建为已关闭），
     *       两种结果本地都终结为 3 关闭，不依赖「事件是否已抵达 Pay」的时间判断；</li>
     *   <li>0 待支付 / 1 支付中：按支付单号关闭，若实际已支付则拒绝本次取消（须走退款）。</li>
     * </ul>
     */
    private void closePaymentIfAny(long tenantId, String orderNo, Integer reasonType) {
        TradeOrder order = orderRepository.findByOrderNo(tenantId, orderNo)
                .orElseThrow(() -> new OrderBusinessException(OrderErrorCode.ORDER_NOT_FOUND,
                        Map.of("orderNo", orderNo)));
        List<OrderPaymentRecord> records = order.getPaymentRecords() == null
                ? List.of() : order.getPaymentRecords();
        OrderPaymentRecord latest = records.stream()
                .max(Comparator.comparingInt(r -> r.getPaymentAttemptNo() == null ? 0 : r.getPaymentAttemptNo()))
                .orElse(null);
        if (latest == null) {
            return;
        }

        // 分支①：支付单创建中（8 占位）→ 按订单号关闭 + 终结占位
        if (latest.getPaymentStatus() == PaymentRecordStatus.CREATE_PENDING) {
            PayCloseRpcResult result = payGateway.closePaymentByOrder(tenantId, order.getId(), orderNo,
                    reasonType);
            latest.completePlaceholder(result == null ? null : result.getPaymentNo(),
                    PaymentRecordStatus.CLOSED);
            orderRepository.update(order);
            log.info("[TRACE][CANCEL] 支付单创建中占位已终结 orderNo={} outcome={}",
                    orderNo, result == null ? null : result.getOutcome());
            return;
        }

        // 分支②：支付单已创建但未支付 → 按支付单号关闭
        if (latest.getPaymentNo() == null || !latest.getPaymentStatus().isClosable()) {
            return;
        }
        PaymentRpcInfo info = payGateway.closePayment("CANCEL:" + orderNo,
                latest.getPaymentNo(), reasonType);
        if (info != null && Integer.valueOf(2).equals(info.getPaymentStatus())) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_PAYMENT_CLOSE_FAILED,
                    Map.of("orderNo", orderNo, "rule", "payment already paid, must refund"));
        }
    }

    /**
     * 释放库存预占：仅当预占仍处于 RESERVED 时调用（已释放/已过期/已扣减均跳过）。
     */
    private void releaseIfReserved(long tenantId, String orderNo, long shopId) {
        TradeOrder order = orderRepository.findByOrderNo(tenantId, orderNo)
                .orElseThrow(() -> new OrderBusinessException(OrderErrorCode.ORDER_NOT_FOUND,
                        Map.of("orderNo", orderNo)));
        if (order.getReservationStatus() != OrderReservationStatus.RESERVED) {
            return;
        }
        inventoryReservationGateway.releaseByOrder(tenantId, shopId, "CANCEL:" + orderNo, orderNo);
    }

    /**
     * 子订单取消归属校验：消费者只能取消自己的订单；店铺端只能取消本店铺订单。
     */
    private void assertOrderPermission(long tenantId, String orderNo, CancelCommand command) {
        TradeOrder order = orderRepository.findByOrderNo(tenantId, orderNo)
                .orElseThrow(() -> new OrderBusinessException(OrderErrorCode.ORDER_NOT_FOUND,
                        Map.of("orderNo", orderNo)));
        if (command.getSource() == CancelTriggerSource.CONSUMER
                && !Objects.equals(command.getOperatorId(), order.getUserId())) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_OWNERSHIP_INVALID,
                    Map.of("orderNo", orderNo));
        }
        if (command.getShopId() != null && !command.getShopId().equals(order.getShopId())) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_OWNERSHIP_INVALID,
                    Map.of("orderNo", orderNo, "rule", "shop scope mismatch"));
        }
    }

    /**
     * 订单组取消归属校验：消费者只能取消自己的订单组。
     */
    private void assertGroupPermission(long tenantId, String groupNo, CancelCommand command) {
        TradeOrderGroup group = orderGroupRepository.findByGroupNo(tenantId, groupNo)
                .orElseThrow(() -> new OrderGroupBusinessException(OrderGroupErrorCode.GROUP_NOT_FOUND,
                        Map.of("groupNo", groupNo)));
        if (command.getSource() == CancelTriggerSource.CONSUMER
                && !Objects.equals(command.getOperatorId(), group.getUserId())) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_OWNERSHIP_INVALID,
                    Map.of("groupNo", groupNo));
        }
    }

    private void markFailedQuietly(long tenantId, OrderOperationType type, String key,
                                   String orderNo, RuntimeException cause) {
        try {
            txService.markCancelFailed(tenantId, type, key, orderNo, cause.getMessage());
        } catch (RuntimeException ignored) {
            log.warn("[TRACE][CANCEL] 标记取消失败状态异常 orderNo={}: {}", orderNo, ignored.getMessage());
        }
    }

    private CancelResult replayOrderResult(long tenantId, String orderNo) {
        TradeOrder order = orderRepository.findByOrderNo(tenantId, orderNo)
                .orElseThrow(() -> new OrderBusinessException(OrderErrorCode.ORDER_NOT_FOUND,
                        Map.of("orderNo", orderNo)));
        return CancelResult.builder()
                .orderNo(orderNo)
                .status(order.getStatus().code())
                .build();
    }

    private CancelResult replayGroupResult(long tenantId, String groupNo) {
        TradeOrderGroup group = orderGroupRepository.findByGroupNo(tenantId, groupNo)
                .orElseThrow(() -> new OrderGroupBusinessException(OrderGroupErrorCode.GROUP_NOT_FOUND,
                        Map.of("groupNo", groupNo)));
        List<TradeOrder> children = orderRepository.findByGroupId(tenantId, group.getId());
        int cancelled = (int) children.stream()
                .filter(c -> c.getStatus() == OrderStatus.CANCELLED || c.getStatus() == OrderStatus.CLOSED)
                .count();
        return CancelResult.builder()
                .groupNo(groupNo)
                .groupStatus(group.getStatus().code())
                .partial(group.getStatus() == OrderGroupStatus.PARTIALLY_CANCELLED)
                .cancelledCount(cancelled)
                .build();
    }

    private static long requireTenant(Long tenantId) {
        if (tenantId == null || tenantId <= 0) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_OWNERSHIP_INVALID,
                    Map.of("rule", "tenantId required"));
        }
        return tenantId;
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_ITEM_INVALID,
                    Map.of("rule", field + " required"));
        }
        return value;
    }
}
