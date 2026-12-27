package com.kemall.trade.order.application.service;

import com.kemall.trade.operation.domain.exception.OperationBusinessException;
import com.kemall.trade.operation.domain.exception.OperationErrorCode;
import com.kemall.trade.operation.domain.model.OrderOperation;
import com.kemall.trade.operation.domain.model.OrderOperationType;
import com.kemall.trade.operation.domain.model.ReplayDecision;
import com.kemall.trade.operation.domain.repository.OrderOperationRepository;
import com.kemall.trade.operation.domain.service.OperationIdempotencyDomainService;
import com.kemall.trade.order.application.dto.CancelCommand;
import com.kemall.trade.order.application.dto.RefundCommand;
import com.kemall.trade.order.application.dto.RefundResult;
import com.kemall.trade.order.application.service.OrderCancelTxService.RefundPrep;
import com.kemall.trade.order.domain.exception.OrderBusinessException;
import com.kemall.trade.order.domain.exception.OrderErrorCode;
import com.kemall.trade.order.domain.model.CancelTriggerSource;
import com.kemall.trade.order.domain.model.RefundOrder;
import com.kemall.trade.order.domain.model.TradeOrder;
import com.kemall.trade.order.domain.repository.OrderRepository;
import com.kemall.trade.order.domain.repository.RefundOrderRepository;
import com.kemall.trade.order.domain.service.RefundAmountCalculator;
import com.kemall.trade.outbox.application.service.OutboxImmediateTrigger;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 退款应用服务（SKU 维度部分退款 + 取消流程内的全额退款）：<b>异步受理式</b>。
 *
 * <p>本服务只负责「受理」，退款执行由 pay-service 消费 {@code trade-refund-request}
 * 事件完成，结果经 {@code pay-order-refund-result} 事件回传，由
 * {@code PayRefundResultConsumer} 落库并推进订单/取消终态。</p>
 *
 * <pre>
 * 本地事务 A：校验可退 + 建退款单（2 处理中）+ 操作记录 + outbox REFUND_REQUESTED  → 立即返回「处理中」
 *      ↓ Kafka trade-refund-request
 * pay-service 执行退款 → Kafka pay-order-refund-result
 *      ↓
 * Trade 结果消费：库存补偿（事务外）→ 本地事务 B（明细/金额/退款单成功/取消终态）
 * </pre>
 *
 * <p>幂等：调用方幂等键 + {@code uk_refund_idempotency} + {@code uk_outbox_event_id}
 * （同一退款单只发一次退款请求）。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RefundAppService {

    /** 退款受理中（Trade refund_order.status = 2 退款处理中） */
    private static final int REFUND_STATUS_PROCESSING = 2;

    private final OrderRepository orderRepository;

    private final OrderOperationRepository operationRepository;

    private final RefundOrderRepository refundOrderRepository;

    private final OrderCancelTxService txService;

    private final OutboxImmediateTrigger outboxImmediateTrigger;

    /**
     * 独立退款（消费者/店铺发起，仅 30 已支付 / 40 履约中）：受理后立即返回。
     */
    public RefundResult refund(RefundCommand command) {
        if (command.getIdempotencyKey() == null || command.getIdempotencyKey().isBlank()) {
            throw new OperationBusinessException(OperationErrorCode.OPERATION_HASH_INVALID,
                    Map.of("rule", "Idempotency-Key required"));
        }
        long tenantId = requireTenant(command.getTenantId());
        String orderNo = command.getOrderNo();
        String key = command.getIdempotencyKey();
        String requestHash = OperationIdempotencyDomainService.hashRequest(
                OperationIdempotencyDomainService.normalizeRequest(command));

        TradeOrder snapshot = orderRepository.findByOrderNo(tenantId, orderNo)
                .orElseThrow(() -> new OrderBusinessException(OrderErrorCode.ORDER_NOT_FOUND,
                        Map.of("orderNo", orderNo)));
        if (command.getSource() == CancelTriggerSource.CONSUMER
                && !Objects.equals(command.getOperatorId(), snapshot.getUserId())) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_OWNERSHIP_INVALID,
                    Map.of("orderNo", orderNo));
        }
        OrderOperation existing = operationRepository.findByIdempotencyKey(tenantId,
                OrderOperationType.SHOP_OTHER, key).orElse(null);
        ReplayDecision decision = OperationIdempotencyDomainService.decideReplay(existing, requestHash);
        switch (decision) {
            case RETURN_SUCCESS_RESULT -> {
                return replayRefund(snapshot, existing);
            }
            case THROW_RECORDED_REJECTION ->
                    throw new OperationBusinessException(OperationErrorCode.OPERATION_REJECTED_DUPLICATE);
            case THROW_MANUAL_REQUIRED ->
                    throw new OperationBusinessException(OperationErrorCode.OPERATION_MANUAL_REQUIRED);
            default -> {
                // EXECUTE_NEW / RETRY_EXECUTION：继续受理
            }
        }

        // 先按快照计算退款金额与明细（供建单复用）
        List<RefundAmountCalculator.LineResult> results = allocatePartial(snapshot, command);
        long refundAmount = RefundAmountCalculator.totalAmount(results);
        boolean fullyRefunded = refundAmount == snapshot.remainingRefundable();

        // 本地事务 A：校验 + 退款单 + 操作记录 + 退款请求事件（同事务落库，投递失败可重扫）
        RefundPrep prep = txService.prepareRefund(tenantId, orderNo, key, requestHash,
                command.getSource(), command.getOperatorId(), existing, results, fullyRefunded,
                null, command.getReason(),
                Boolean.TRUE.equals(command.getSkipInventoryCompensate()));
        // 事务已提交：立即投递退款请求事件（正常毫秒级到达 pay-service，失败由定时扫描兜底）
        outboxImmediateTrigger.trigger();

        TradeOrder latest = orderRepository.findByOrderNo(tenantId, orderNo).orElse(snapshot);
        log.info("[TRACE][REFUND] 退款已受理 orderNo={} refundNo={} refundOrderId={} amount={} fullyRefunded={}",
                orderNo, prep.refundNo(), prep.refundOrderId(), refundAmount, fullyRefunded);
        return RefundResult.builder()
                .orderNo(orderNo)
                .refundNo(prep.refundNo())
                .refundOrderId(prep.refundOrderId())
                .refundAmount(refundAmount)
                .totalRefundedAmount(latest.getAmount().refundedAmount())
                .fullyRefunded(latest.isFullyRefunded())
                .refundStatus(REFUND_STATUS_PROCESSING)
                .status(latest.getStatus().code())
                .build();
    }

    /**
     * 售后侧退款入口（aftersale-service 经 RPC 发起）：固定店铺来源，复用既有退款链路。
     */
    public RefundResult refundForAftersale(RefundCommand command) {
        command.setSource(CancelTriggerSource.SHOP_MEMBER);
        return refund(command);
    }

    /**
     * 取消流程内退款：受理全额退剩余实付（订单停留 80 取消中，退款成功事件到达后推进 60 已取消）。
     */
    public RefundResult refundForCancellation(CancelCommand command, String orderNo, String cancelKey) {
        long tenantId = requireTenant(command.getTenantId());
        TradeOrder order = orderRepository.findByOrderNo(tenantId, orderNo)
                .orElseThrow(() -> new OrderBusinessException(OrderErrorCode.ORDER_NOT_FOUND,
                        Map.of("orderNo", orderNo)));
        long target = order.remainingRefundable();
        if (target <= 0) {
            txService.completeCancelledWithoutRefund(tenantId, orderNo, cancelKey,
                    command.getSource(), command.getOperatorId(),
                    command.getReasonType(), command.getReason());
            return refundResultOf(tenantId, orderNo, null, 0);
        }
        List<RefundAmountCalculator.LineResult> results =
                RefundAmountCalculator.allocateRemaining(order.getItems(), target);
        // 本地事务 A：建退款单（3 订单取消退款）+ 退款请求事件
        RefundPrep prep = txService.prepareCancellationRefund(tenantId, orderNo, cancelKey,
                command.getReasonType(), command.getReason(), results);
        outboxImmediateTrigger.trigger();
        log.info("[TRACE][REFUND] 取消退款已受理 orderNo={} refundNo={} refundOrderId={} amount={}",
                orderNo, prep.refundNo(), prep.refundOrderId(), target);
        return RefundResult.builder()
                .orderNo(orderNo)
                .refundNo(prep.refundNo())
                .refundOrderId(prep.refundOrderId())
                .refundAmount(target)
                .totalRefundedAmount(order.getAmount().refundedAmount())
                .fullyRefunded(false)
                .refundStatus(REFUND_STATUS_PROCESSING)
                .status(order.getStatus().code())
                .build();
    }

    // ------------------------------------------------------------------
    // 内部
    // ------------------------------------------------------------------

    private List<RefundAmountCalculator.LineResult> allocatePartial(TradeOrder order, RefundCommand command) {
        List<RefundAmountCalculator.LineRequest> lines = command.getLines() == null ? List.of()
                : command.getLines().stream()
                .map(l -> new RefundAmountCalculator.LineRequest(l.getSkuId(),
                        l.getQuantity() == null ? 0L : l.getQuantity()))
                .toList();
        return RefundAmountCalculator.allocatePartial(order.getItems(), lines, order.remainingRefundable());
    }

    /**
     * 幂等重放：退款状态取退款单当前状态（受理中/已成功/已失败均如实返回）。
     */
    private RefundResult replayRefund(TradeOrder order, OrderOperation existing) {
        long amount = parseAmount(existing.getResultMessage());
        Integer refundStatus = refundOrderRepository
                .findByIdempotencyKey(order.getTenantId(), existing.getIdempotencyKey())
                .map(RefundOrder::getStatus)
                .map(status -> status.code())
                .orElse(REFUND_STATUS_PROCESSING);
        return RefundResult.builder()
                .orderNo(order.getOrderNo())
                .refundNo(existing.getResultCode())
                .refundAmount(amount)
                .totalRefundedAmount(order.getAmount().refundedAmount())
                .fullyRefunded(order.isFullyRefunded())
                .refundStatus(refundStatus)
                .status(order.getStatus().code())
                .build();
    }

    private RefundResult refundResultOf(long tenantId, String orderNo, String refundNo, long refundAmount) {
        TradeOrder latest = orderRepository.findByOrderNo(tenantId, orderNo)
                .orElseThrow(() -> new OrderBusinessException(OrderErrorCode.ORDER_NOT_FOUND,
                        Map.of("orderNo", orderNo)));
        return RefundResult.builder()
                .orderNo(orderNo)
                .refundNo(refundNo)
                .refundAmount(refundAmount)
                .totalRefundedAmount(latest.getAmount().refundedAmount())
                .fullyRefunded(latest.isFullyRefunded())
                .status(latest.getStatus().code())
                .build();
    }

    private static long parseAmount(String value) {
        if (value == null) {
            return 0L;
        }
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    private static long requireTenant(Long tenantId) {
        if (tenantId == null || tenantId <= 0) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_OWNERSHIP_INVALID,
                    Map.of("rule", "tenantId required"));
        }
        return tenantId;
    }
}
