package com.kemall.trace.order.application.service;

import com.kemall.inventory.api.rpc.dto.StockCompensateLineRpc;
import com.kemall.pay.api.rpc.dto.RefundRpcInfo;
import com.kemall.pay.api.rpc.dto.RefundRpcRequest;
import com.kemall.trace.operation.domain.exception.OperationBusinessException;
import com.kemall.trace.operation.domain.exception.OperationErrorCode;
import com.kemall.trace.operation.domain.model.OrderOperation;
import com.kemall.trace.operation.domain.model.OrderOperationType;
import com.kemall.trace.operation.domain.model.ReplayDecision;
import com.kemall.trace.operation.domain.repository.OrderOperationRepository;
import com.kemall.trace.operation.domain.service.OperationIdempotencyDomainService;
import com.kemall.trace.order.application.dto.CancelCommand;
import com.kemall.trace.order.application.dto.RefundCommand;
import com.kemall.trace.order.application.dto.RefundResult;
import com.kemall.trace.order.domain.exception.OrderBusinessException;
import com.kemall.trace.order.domain.exception.OrderErrorCode;
import com.kemall.trace.order.domain.gateway.InventoryCompensateGateway;
import com.kemall.trace.order.domain.gateway.PayGateway;
import com.kemall.trace.order.domain.model.OrderPaymentRecord;
import com.kemall.trace.order.domain.model.CancelTriggerSource;
import com.kemall.trace.order.domain.model.TradeOrder;
import com.kemall.trace.order.domain.repository.OrderRepository;
import com.kemall.trace.order.domain.service.RefundAmountCalculator;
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
 *   <li>Pay 退款（幂等，结果未知以同键重放）；</li>
 *   <li>退款成功后执行<b>独立库存补偿入库</b>（幂等，禁止对已扣减预占执行释放）；</li>
 *   <li>本地事务落库（明细/支付记录/订单金额），退满则完成取消终态。</li>
 * </ol>
 * <p>RPC 全部在本地事务之外，不跨 RPC 持有数据库事务。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RefundAppService {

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

        // 本地事务：校验可退 + 操作记录（处理中）
        txService.prepareRefund(tenantId, orderNo, key, requestHash,
                command.getSource(), command.getOperatorId(), existing);

        TradeOrder order = orderRepository.findByOrderNo(tenantId, orderNo)
                .orElseThrow(() -> new OrderBusinessException(OrderErrorCode.ORDER_NOT_FOUND,
                        Map.of("orderNo", orderNo)));
        List<RefundAmountCalculator.LineRequest> lines = command.getLines() == null ? List.of()
                : command.getLines().stream()
                .map(l -> new RefundAmountCalculator.LineRequest(l.getSkuId(),
                        l.getQuantity() == null ? 0L : l.getQuantity()))
                .toList();
        List<RefundAmountCalculator.LineResult> results = RefundAmountCalculator.allocatePartial(
                order.getItems(), lines, order.remainingRefundable());
        long refundAmount = RefundAmountCalculator.totalAmount(results);
        boolean fullyRefunded = refundAmount == order.remainingRefundable();

        try {
            RefundRpcInfo info = executeRefundRpc(order, key, refundAmount, command.getReason());
            compensateIfNeeded(order, key, results, info.getRefundNo());
            return txService.applyRefundResult(tenantId, orderNo, results, info.getRefundNo(),
                    refundAmount, fullyRefunded, OrderOperationType.SHOP_OTHER, key,
                    command.getSource(), command.getOperatorId(), null, command.getReason());
        } catch (RuntimeException e) {
            txService.markCancelFailed(tenantId, OrderOperationType.SHOP_OTHER, key, orderNo, e.getMessage());
            throw e;
        }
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
        RefundRpcInfo info = executeRefundRpc(order, cancelKey, target, command.getReason());
        compensateIfNeeded(order, cancelKey, results, info.getRefundNo());
        return txService.applyRefundResult(tenantId, orderNo, results, info.getRefundNo(), target,
                true, OrderOperationType.CANCEL_ORDER, cancelKey,
                command.getSource(), command.getOperatorId(),
                command.getReasonType(), command.getReason());
    }

    // ------------------------------------------------------------------
    // 内部
    // ------------------------------------------------------------------

    /**
     * 调用 Pay 退款；结果非成功一律视为失败（同键重放由 Pay 侧幂等保证）。
     */
    private RefundRpcInfo executeRefundRpc(TradeOrder order, String key, long refundAmount, String reason) {
        OrderPaymentRecord record = latestRefundablePaymentRecord(order);
        RefundRpcRequest request = new RefundRpcRequest();
        request.setTenantId(order.getTenantId());
        request.setShopId(order.getShopId());
        request.setOrderId(order.getId());
        request.setOrderNo(order.getOrderNo());
        request.setPaymentNo(record.getPaymentNo());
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
        if (info == null || !Integer.valueOf(1).equals(info.getRefundStatus())) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_REFUND_RPC_FAILED,
                    Map.of("orderNo", order.getOrderNo(),
                            "refundStatus", String.valueOf(info == null ? null : info.getRefundStatus())));
        }
        return info;
    }

    /**
     * 库存补偿入库：同一退款单号已落库则跳过（幂等），否则按退款明细执行独立入库。
     */
    private void compensateIfNeeded(TradeOrder order, String key,
                                    List<RefundAmountCalculator.LineResult> results, String refundNo) {
        boolean alreadyApplied = order.getPaymentRecords() != null && refundNo != null
                && order.getPaymentRecords().stream()
                .anyMatch(record -> refundNo.equals(record.getLastRefundNo()));
        if (alreadyApplied) {
            return;
        }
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
