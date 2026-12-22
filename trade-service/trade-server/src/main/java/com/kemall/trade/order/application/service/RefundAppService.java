package com.kemall.trade.order.application.service;

import com.kemall.inventory.api.rpc.dto.StockCompensateLineRpc;
import com.kemall.pay.api.rpc.dto.RefundRpcInfo;
import com.kemall.pay.api.rpc.dto.RefundRpcRequest;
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
import com.kemall.trade.order.domain.gateway.InventoryCompensateGateway;
import com.kemall.trade.order.domain.gateway.PayGateway;
import com.kemall.trade.order.domain.model.CancelTriggerSource;
import com.kemall.trade.order.domain.model.OrderPaymentRecord;
import com.kemall.trade.order.domain.model.TradeOrder;
import com.kemall.trade.order.domain.repository.OrderRepository;
import com.kemall.trade.order.domain.service.RefundAmountCalculator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 退款应用服务（SKU 维度部分退款 + 取消流程内的全额退款）。
 *
 * <p>执行顺序严格遵守 DDL 实现约束：</p>
 * <ol>
 *   <li>本地事务 A：校验可退 + 创建退款单（2 退款处理中）+ 操作记录；</li>
 *   <li>Pay 退款（幂等，携带 tradeRefundOrderId / tradeRefundNo 作为业务身份，结果未知以同键重放）；</li>
 *   <li>退款成功后执行<b>独立库存补偿入库</b>（幂等，禁止对已扣减预占执行释放）；</li>
 *   <li>本地事务 B：明细/支付记录/订单金额/退款单成功回写，退满则完成取消终态。</li>
 * </ol>
 * <p>RPC 全部在本地事务之外，不跨 RPC 持有数据库事务。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RefundAppService {

    /** Pay 退款状态：2 退款成功 */
    private static final int PAY_REFUND_SUCCESS = 2;

    /** Pay 退款状态：3 明确失败 / 4 已关闭（预占已在 Pay 侧释放） */
    private static final int PAY_REFUND_FAILED = 3;

    private static final int PAY_REFUND_CLOSED = 4;

    private final OrderRepository orderRepository;

    private final OrderOperationRepository operationRepository;

    private final OrderCancelTxService txService;

    private final PayGateway payGateway;

    private final InventoryCompensateGateway compensateGateway;

    /**
     * 独立退款（消费者/店铺发起，仅 30 已支付 / 40 履约中）。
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
                // EXECUTE_NEW / RETRY_EXECUTION：继续执行
            }
        }

        // 先按快照计算退款金额与明细（供建单与后续落库复用）
        List<RefundAmountCalculator.LineResult> results = allocatePartial(snapshot, command);
        long refundAmount = RefundAmountCalculator.totalAmount(results);
        boolean fullyRefunded = refundAmount == snapshot.remainingRefundable();

        // 本地事务 A：校验 + 退款单（含 tradeRefundOrderId/No）+ 操作记录
        RefundPrep prep = txService.prepareRefund(tenantId, orderNo, key, requestHash,
                command.getSource(), command.getOperatorId(), existing, results, fullyRefunded,
                null, command.getReason());

        TradeOrder order = orderRepository.findByOrderNo(tenantId, orderNo)
                .orElseThrow(() -> new OrderBusinessException(OrderErrorCode.ORDER_NOT_FOUND,
                        Map.of("orderNo", orderNo)));
        try {
            RefundRpcInfo info = executeRefundRpc(order, key, refundAmount, command.getReason(),
                    prep.refundOrderId(), prep.refundNo());
            if (!Boolean.TRUE.equals(command.getSkipInventoryCompensate())) {
                compensateIfNeeded(order, key, results, info.getRefundNo());
            }
            return txService.applyRefundResult(tenantId, orderNo, results, info.getRefundNo(),
                    refundAmount, fullyRefunded, OrderOperationType.SHOP_OTHER, key,
                    command.getSource(), command.getOperatorId(), null, command.getReason(),
                    prep.refundOrderId());
        } catch (RuntimeException e) {
            txService.markCancelFailed(tenantId, OrderOperationType.SHOP_OTHER, key, orderNo, e.getMessage());
            throw e;
        }
    }

    /**
     * 售后侧退款入口（aftersale-service 经 RPC 发起）：固定店铺来源，复用既有退款链路。
     */
    public RefundResult refundForAftersale(RefundCommand command) {
        command.setSource(CancelTriggerSource.SHOP_MEMBER);
        return refund(command);
    }

    /**
     * 取消流程内退款：全额退剩余实付并完成取消终态（由统一取消引擎调用）。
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
        // 本地事务 A：建退款单（3 订单取消退款）
        RefundPrep prep = txService.prepareCancellationRefund(tenantId, orderNo, cancelKey,
                command.getReasonType(), command.getReason(), results);
        RefundRpcInfo info = executeRefundRpc(order, cancelKey, target, command.getReason(),
                prep.refundOrderId(), prep.refundNo());
        compensateIfNeeded(order, cancelKey, results, info.getRefundNo());
        return txService.applyRefundResult(tenantId, orderNo, results, info.getRefundNo(), target,
                true, OrderOperationType.CANCEL_ORDER, cancelKey,
                command.getSource(), command.getOperatorId(),
                command.getReasonType(), command.getReason(), prep.refundOrderId());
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
     * 调用 Pay 退款：携带 Trade 退款单业务身份，并按返回状态分派。
     *
     * <p>2 成功返回；3/4 明确失败回写退款单为失败并抛出；0/1/5 与通道异常视为结果未知，
     * 保留退款单处理中，由调用方以同一幂等键重放。</p>
     */
    private RefundRpcInfo executeRefundRpc(TradeOrder order, String key, long refundAmount, String reason,
                                           Long refundOrderId, String tradeRefundNo) {
        OrderPaymentRecord record = latestRefundablePaymentRecord(order);
        RefundRpcRequest request = new RefundRpcRequest();
        request.setTenantId(order.getTenantId());
        request.setShopId(order.getShopId());
        request.setOrderId(order.getId());
        request.setOrderNo(order.getOrderNo());
        request.setPaymentNo(record.getPaymentNo());
        // Trade 退款单业务身份：Pay 侧按 (tenant_id, trade_refund_order_id) 唯一
        request.setTradeRefundOrderId(refundOrderId);
        request.setTradeRefundNo(tradeRefundNo);
        request.setRefundAmount(refundAmount);
        request.setCurrency(order.getCurrency());
        request.setReason(reason);
        RefundRpcInfo info;
        try {
            info = payGateway.refund("REFUND:" + key, request);
        } catch (OrderBusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_REFUND_RPC_FAILED,
                    Map.of("orderNo", order.getOrderNo(), "reason", String.valueOf(e.getMessage())));
        }
        if (info == null) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_REFUND_RPC_FAILED,
                    Map.of("orderNo", order.getOrderNo(), "rule", "null refund result"));
        }
        Integer status = info.getRefundStatus();
        if (status != null && status == PAY_REFUND_SUCCESS) {
            return info;
        }
        if (status != null && (status == PAY_REFUND_FAILED || status == PAY_REFUND_CLOSED)) {
            // 明确失败：Pay 已释放预占，Trade 退款单置 4 退款失败（须以新请求重试）
            txService.markRefundFailed(refundOrderId,
                    "Pay退款明确失败 status=" + status + " " + info.getRefundNo());
            throw new OrderBusinessException(OrderErrorCode.ORDER_REFUND_RPC_FAILED,
                    Map.of("orderNo", order.getOrderNo(), "refundStatus", String.valueOf(status)));
        }
        // 0/1/5 结果未知：保留处理中，调用方以同键重放
        throw new OrderBusinessException(OrderErrorCode.ORDER_REFUND_RPC_FAILED,
                Map.of("orderNo", order.getOrderNo(), "refundStatus", String.valueOf(status)));
    }

    /**
     * 库存补偿入库：幂等由补偿幂等键（COMPENSATE:{key}）保证，重复调用返回首次结果。
     */
    private void compensateIfNeeded(TradeOrder order, String key,
                                    List<RefundAmountCalculator.LineResult> results, String refundNo) {
        List<StockCompensateLineRpc> lines = results.stream().map(result -> {
            StockCompensateLineRpc line = new StockCompensateLineRpc();
            line.setSkuId(result.skuId());
            line.setQuantity(result.quantity());
            return line;
        }).toList();
        compensateGateway.compensate("COMPENSATE:" + key, order.getTenantId(),
                order.getShopId(), order.getOrderNo(), lines);
    }

    private OrderPaymentRecord latestRefundablePaymentRecord(TradeOrder order) {
        List<OrderPaymentRecord> records = order.getPaymentRecords() == null
                ? List.of() : order.getPaymentRecords();
        return records.stream()
                .filter(OrderPaymentRecord::isRefundable)
                .max(Comparator.comparingInt(r -> r.getPaymentAttemptNo() == null ? 0 : r.getPaymentAttemptNo()))
                .orElseThrow(() -> new OrderBusinessException(OrderErrorCode.ORDER_PAYMENT_RECORD_INVALID,
                        Map.of("orderNo", String.valueOf(order.getOrderNo()))));
    }

    private RefundResult replayRefund(TradeOrder order, OrderOperation existing) {
        long amount = parseAmount(existing.getResultMessage());
        return RefundResult.builder()
                .orderNo(order.getOrderNo())
                .refundNo(existing.getResultCode())
                .refundAmount(amount)
                .totalRefundedAmount(order.getAmount().refundedAmount())
                .fullyRefunded(order.isFullyRefunded())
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
