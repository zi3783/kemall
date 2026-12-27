package com.kemall.trade.order.application.service;

import com.kemall.inventory.api.rpc.dto.StockCompensateLineRpc;
import com.kemall.trade.operation.domain.model.OrderOperation;
import com.kemall.trade.operation.domain.model.OrderOperationType;
import com.kemall.trade.operation.domain.repository.OrderOperationRepository;
import com.kemall.trade.order.domain.exception.OrderBusinessException;
import com.kemall.trade.order.domain.exception.OrderErrorCode;
import com.kemall.trade.order.domain.gateway.InventoryCompensateGateway;
import com.kemall.trade.order.domain.model.CancelTriggerSource;
import com.kemall.trade.order.domain.model.RefundOrder;
import com.kemall.trade.order.domain.model.RefundOrderStatus;
import com.kemall.trade.order.domain.model.RefundType;
import com.kemall.trade.order.domain.model.TradeOrder;
import com.kemall.trade.order.domain.repository.OrderRepository;
import com.kemall.trade.order.domain.repository.RefundOrderRepository;
import com.kemall.trade.order.domain.service.RefundAmountCalculator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 退款结果事件编排（事务外库存补偿 + 本地事务落库）。
 *
 * <p>由 {@code PayRefundResultConsumer} 调用，处理 pay-service 的
 * {@code pay-order-refund-result} 事件：</p>
 * <ol>
 *   <li>按 tradeRefundOrderId 定位退款单（幂等：已成功/已终态直接跳过）；</li>
 *   <li>退款成功：先执行<b>独立库存补偿入库</b>（事务外 RPC，幂等键
 *       {@code COMPENSATE:{refundOrderId}}；售后退货退款跳过），
 *       再经 {@link OrderCancelTxService#applyRefundResult} 落库并推进取消终态；</li>
 *   <li>退款失败：退款单置 4 退款失败 + 操作记录可重试失败（订单停留 80 取消中，可重试）。</li>
 * </ol>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RefundEventAppService {

    private final OrderRepository orderRepository;

    private final RefundOrderRepository refundOrderRepository;

    private final OrderOperationRepository operationRepository;

    private final OrderCancelTxService txService;

    private final InventoryCompensateGateway compensateGateway;

    /**
     * 退款成功事件处理（幂等：同退款单重复投递只落库一次）。
     */
    public void onRefundSuccess(long tenantId, long tradeRefundOrderId, String payRefundNo) {
        RefundOrder refundOrder = locate(tenantId, tradeRefundOrderId, "success");
        if (refundOrder == null) {
            return;
        }
        if (refundOrder.isSuccess()) {
            log.info("[TRACE][REFUND] 退款成功事件重复投递，跳过 refundNo={}", refundOrder.getRefundNo());
            return;
        }
        if (refundOrder.getStatus() != RefundOrderStatus.PROCESSING
                && refundOrder.getStatus() != RefundOrderStatus.APPLIED) {
            log.warn("[TRACE][REFUND] 退款单状态非处理中，忽略成功事件 refundNo={} status={}",
                    refundOrder.getRefundNo(), refundOrder.getStatus().code());
            return;
        }
        TradeOrder order = orderRepository.findById(tenantId, refundOrder.getOrderId())
                .orElseThrow(() -> new OrderBusinessException(OrderErrorCode.ORDER_NOT_FOUND,
                        Map.of("orderId", String.valueOf(refundOrder.getOrderId()))));
        List<RefundAmountCalculator.LineResult> lines = linesOf(refundOrder);

        // 库存补偿：事务外 RPC，必须在落库之前完成（幂等键绑定退款单，可安全重投）
        if (!refundOrder.isSkipInventoryCompensate()) {
            compensate(order, refundOrder, lines);
        }

        boolean completeCancel = refundOrder.getRefundType() == RefundType.CANCEL
                || refundOrder.getRefundAmount() >= order.remainingRefundable();
        OperationContext context = resolveOperation(tenantId, refundOrder);
        txService.applyRefundResult(tenantId, order.getOrderNo(), lines, payRefundNo,
                refundOrder.getRefundAmount(), completeCancel, context.type(), context.key(),
                context.source(), context.operatorId(), refundOrder.getReasonType(),
                refundOrder.getReason(), refundOrder.getId());
        log.info("[TRACE][REFUND] 退款成功事件已落库 refundNo={} orderNo={} amount={} completeCancel={}",
                refundOrder.getRefundNo(), order.getOrderNo(), refundOrder.getRefundAmount(), completeCancel);
    }

    /**
     * 退款失败事件处理：退款单置失败 + 操作记录可重试失败；订单停留 80 取消中，可同幂等键重试。
     */
    public void onRefundFailed(long tenantId, long tradeRefundOrderId, String reason) {
        RefundOrder refundOrder = locate(tenantId, tradeRefundOrderId, "failed");
        if (refundOrder == null || refundOrder.isSuccess() || refundOrder.isTerminalFailed()) {
            return;
        }
        OperationContext context = resolveOperation(tenantId, refundOrder);
        String orderNo = orderRepository.findById(tenantId, refundOrder.getOrderId())
                .map(TradeOrder::getOrderNo).orElse(null);
        txService.markRefundFailed(refundOrder.getId(), reason);
        txService.markCancelFailed(tenantId, context.type(), context.key(), orderNo, reason);
        log.warn("[TRACE][REFUND] 退款失败事件已处理 refundNo={} orderNo={} reason={}",
                refundOrder.getRefundNo(), orderNo, reason);
    }

    // ------------------------------------------------------------------
    // 内部
    // ------------------------------------------------------------------

    private RefundOrder locate(long tenantId, long tradeRefundOrderId, String phase) {
        RefundOrder refundOrder = refundOrderRepository.findById(tradeRefundOrderId).orElse(null);
        if (refundOrder == null) {
            log.warn("[TRACE][REFUND] 退款结果事件未匹配退款单 phase={} refundOrderId={}",
                    phase, tradeRefundOrderId);
            return null;
        }
        if (!Objects.equals(refundOrder.getTenantId(), tenantId)) {
            log.warn("[TRACE][REFUND] 退款结果事件租户不匹配 phase={} refundOrderId={} eventTenant={}",
                    phase, tradeRefundOrderId, tenantId);
            return null;
        }
        return refundOrder;
    }

    private List<RefundAmountCalculator.LineResult> linesOf(RefundOrder refundOrder) {
        List<RefundAmountCalculator.LineResult> lines = refundOrder.getItems() == null ? List.of()
                : refundOrder.getItems().stream()
                .map(item -> new RefundAmountCalculator.LineResult(item.getSkuId(),
                        item.getRefundQuantity() == null ? 0L : item.getRefundQuantity(),
                        item.getRefundAmount() == null ? 0L : item.getRefundAmount()))
                .toList();
        if (lines.isEmpty()) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_ITEM_INVALID,
                    Map.of("refundNo", refundOrder.getRefundNo(), "rule", "refund items missing"));
        }
        return lines;
    }

    private void compensate(TradeOrder order, RefundOrder refundOrder,
                            List<RefundAmountCalculator.LineResult> lines) {
        List<StockCompensateLineRpc> rpcLines = lines.stream().map(line -> {
            StockCompensateLineRpc rpc = new StockCompensateLineRpc();
            rpc.setSkuId(line.skuId());
            rpc.setQuantity(line.quantity());
            return rpc;
        }).toList();
        compensateGateway.compensate("COMPENSATE:" + refundOrder.getId(), order.getTenantId(),
                order.getShopId(), order.getOrderNo(), rpcLines);
        log.info("[TRACE][REFUND] 库存补偿入库完成 refundNo={} orderNo={} lines={}",
                refundOrder.getRefundNo(), order.getOrderNo(), rpcLines.size());
    }

    /**
     * 定位受理该退款的订单操作（操作类型由退款类型推导，操作键在退款单上留痕）。
     */
    private OperationContext resolveOperation(long tenantId, RefundOrder refundOrder) {
        OrderOperationType type = refundOrder.getRefundType() == RefundType.CANCEL
                ? OrderOperationType.CANCEL_ORDER : OrderOperationType.SHOP_OTHER;
        String key = refundOrder.getOperationKey() == null || refundOrder.getOperationKey().isBlank()
                ? refundOrder.getIdempotencyKey() : refundOrder.getOperationKey();
        OrderOperation operation = operationRepository.findByIdempotencyKey(tenantId, type, key).orElse(null);
        CancelTriggerSource source = CancelTriggerSource.SYSTEM;
        Long operatorId = null;
        if (operation != null) {
            operatorId = operation.getOperatorId();
            try {
                source = CancelTriggerSource.fromCode(operation.getOperatorType());
            } catch (RuntimeException ignored) {
                // 来源码异常时按系统来源处理（仅影响状态日志留痕）
            }
        }
        return new OperationContext(type, key, source, operatorId);
    }

    /**
     * 订单操作上下文（类型 / 幂等键 / 来源 / 操作人）。
     */
    private record OperationContext(OrderOperationType type, String key,
                                    CancelTriggerSource source, Long operatorId) {
    }
}
