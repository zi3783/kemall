package com.kemall.aftersale.aftersale.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.aftersale.aftersale.application.dto.AftersaleStartRefundCommand;
import com.kemall.aftersale.aftersale.application.support.AftersaleOperationGate;
import com.kemall.aftersale.aftersale.domain.exception.AftersaleBusinessException;
import com.kemall.aftersale.aftersale.domain.exception.AftersaleErrorCode;
import com.kemall.aftersale.aftersale.domain.gateway.TradeAftersaleGateway;
import com.kemall.aftersale.aftersale.domain.model.AftersaleItem;
import com.kemall.aftersale.aftersale.domain.model.AftersaleLog;
import com.kemall.aftersale.aftersale.domain.model.AftersaleOrder;
import com.kemall.aftersale.aftersale.domain.model.AftersaleStatus;
import com.kemall.aftersale.aftersale.domain.model.AftersaleType;
import com.kemall.aftersale.aftersale.domain.repository.AftersaleLogRepository;
import com.kemall.aftersale.aftersale.domain.repository.AftersaleOrderRepository;
import com.kemall.aftersale.operation.domain.model.AftersaleOperation;
import com.kemall.aftersale.operation.domain.model.OperatorType;
import com.kemall.aftersale.outbox.application.service.OutboxImmediateTrigger;
import com.kemall.aftersale.outbox.domain.model.OutboxMessage;
import com.kemall.aftersale.outbox.domain.repository.OutboxRepository;
import com.kemall.aftersale.refund.domain.model.AftersaleRefundItem;
import com.kemall.aftersale.refund.domain.model.AftersaleRefundRecord;
import com.kemall.aftersale.refund.domain.model.RefundRecordStatus;
import com.kemall.aftersale.refund.domain.repository.AftersaleRefundRepository;
import com.kemall.trade.api.rpc.dto.AfterSaleRefundLineRpc;
import com.kemall.trade.api.rpc.dto.AftersaleRefundRpcRequest;
import com.kemall.trade.api.rpc.dto.AftersaleRefundRpcResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 退款编排发起本地事务（店铺端 / 审核通过自动钩子共用）。
 *
 * <p>事务内顺序：主单+明细行锁 → 状态校验（type=1 仅退款从 20 审核通过发起、
 * type=2 退货退款从 80 处理中发起）→ 明细转入退款处理中（全额口径）→
 * Trade createRefund（事务内 RPC，幂等键 AFTERSALE-REFUND:{aftersaleNo}，
 * 失败整体回滚可重试）→ 退款关联记录落库 → REFUND_CREATED 事件 →
 * 同步成功（result.refundStatus=3）时直接推进明细与主单终态。</p>
 *
 * <p>库存补偿开关：仅退款（type=1）由 Trade 退款链路补偿入库；
 * 退货退款（type=2）实物经售后验收入库，置 skipInventoryCompensate 避免重复累加。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AftersaleRefundOrchestrationTxService {

    /** Trade createRefund 幂等键前缀（同一售后单仅一笔退款单） */
    public static final String REFUND_IDEMPOTENCY_PREFIX = "AFTERSALE-REFUND:";

    /** 退款原因（Trade 侧留痕，携带售后单号便于追溯） */
    private static final String REFUND_REASON_PREFIX = "AFTERSALE:";

    private final AftersaleOrderRepository orderRepository;

    private final AftersaleLogRepository logRepository;

    private final AftersaleRefundRepository refundRepository;

    private final TradeAftersaleGateway tradeAftersaleGateway;

    private final RefundProgressTxService refundProgressTxService;

    private final OutboxRepository outboxRepository;

    private final OutboxImmediateTrigger outboxImmediateTrigger;

    private final AftersaleOperationGate operationGate;

    private final ObjectMapper objectMapper;

    /**
     * 执行退款编排发起（本地事务）。
     */
    @Transactional(rollbackFor = Exception.class)
    public AftersaleOrder execute(AftersaleStartRefundCommand command, Long operationId) {
        LocalDateTime now = LocalDateTime.now();

        // 主单+明细行锁（固定顺序）
        AftersaleOrder located = orderRepository.findByAftersaleNo(command.tenantId(), command.aftersaleNo())
                .orElseThrow(() -> new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_NOT_FOUND,
                        Map.of("aftersaleNo", command.aftersaleNo())));
        AftersaleOrder order = orderRepository.findByIdForUpdate(command.tenantId(), command.shopId(),
                located.getId()).orElseThrow(() -> new AftersaleBusinessException(
                AftersaleErrorCode.AFTERSALE_NOT_FOUND, Map.of("aftersaleNo", command.aftersaleNo())));

        // 状态校验：type=1 从 20 审核通过发起；type=2 从 80 处理中发起
        boolean validEntry = (order.getType() == AftersaleType.REFUND_ONLY
                && order.getStatus() == AftersaleStatus.APPROVED)
                || (order.getType() == AftersaleType.RETURN_REFUND
                && order.getStatus() == AftersaleStatus.PROCESSING);
        if (!validEntry) {
            throw new AftersaleBusinessException(AftersaleErrorCode.REFUND_STATUS_INVALID,
                    Map.of("aftersaleNo", command.aftersaleNo(),
                            "type", String.valueOf(order.getType().code()),
                            "status", String.valueOf(order.getStatus().code())));
        }
        if (order.getApprovedAmount() == null || order.getApprovedAmount() <= 0) {
            throw new AftersaleBusinessException(AftersaleErrorCode.REFUND_STATUS_INVALID,
                    Map.of("aftersaleNo", command.aftersaleNo(), "rule", "approvedAmount must be positive"));
        }

        // 明细全额转入退款处理中（approvedQty / approvedAmount），主单 → 90 退款中
        int fromStatus = order.getStatus().code();
        Map<Long, Long> qtyByItemId = new LinkedHashMap<>();
        Map<Long, Long> amountByItemId = new LinkedHashMap<>();
        order.sortedItems().forEach(item -> {
            if (nz(item.getApprovedQty()) > 0) {
                qtyByItemId.put(item.getId(), item.getApprovedQty());
                amountByItemId.put(item.getId(), nz(item.getApprovedAmount()));
            }
        });
        order.startRefund(qtyByItemId, amountByItemId, now);
        orderRepository.update(order);

        // Trade 创建退款单（事务内 RPC：失败整体回滚，幂等键续跑重放首次结果）
        AftersaleRefundRpcRequest request = new AftersaleRefundRpcRequest();
        request.setTenantId(command.tenantId());
        request.setOrderNo(order.getOrderNo());
        request.setLines(refundLines(order));
        request.setReason(REFUND_REASON_PREFIX + order.getAftersaleNo());
        request.setSkipInventoryCompensate(order.getType() == AftersaleType.RETURN_REFUND);
        AftersaleRefundRpcResult result = tradeAftersaleGateway.createRefund(
                REFUND_IDEMPOTENCY_PREFIX + order.getAftersaleNo(), request);
        if (result == null || result.getRefundNo() == null || result.getRefundNo().isBlank()
                || result.getRefundOrderId() == null || result.getRefundOrderId() <= 0) {
            // 留痕字段缺失无法落关联记录：按失败处理（整体回滚，可重试）
            throw new AftersaleBusinessException(AftersaleErrorCode.REFUND_RPC_FAILED,
                    Map.of("aftersaleNo", command.aftersaleNo(),
                            "reason", "refundNo/refundOrderId missing"));
        }

        // 退款关联记录落库（明细按 aftersale_item_id 升序）
        RefundRecordStatus recordStatus = RefundRecordStatus.fromCode(result.getRefundStatus());
        AftersaleRefundRecord record = AftersaleRefundRecord.builder()
                .id(IdWorker.getId())
                .tenantId(command.tenantId())
                .shopId(command.shopId())
                .aftersaleId(order.getId())
                .tradeRefundOrderId(result.getRefundOrderId())
                .refundNo(result.getRefundNo())
                .refundAmount(result.getRefundAmount() == null ? order.getApprovedAmount()
                        : result.getRefundAmount())
                .currency(order.getCurrency())
                .status(recordStatus == null ? RefundRecordStatus.APPLIED : recordStatus)
                .createdAt(now)
                .items(refundRecordItems(command, order))
                .build();
        refundRepository.save(record);

        // REFUND_CREATED 事件（创建事实，eventId 含退款单号）
        outboxRepository.save(OutboxMessage.of(OutboxMessage.EVENT_AFTERSALE_REFUND_CREATED,
                OutboxMessage.EVENT_ID_PREFIX_REFUND_CREATED + order.getAftersaleNo()
                        + ":" + result.getRefundNo(),
                command.tenantId(), command.shopId(), order.getId(), order.getAftersaleNo(),
                toJson(refundCreatedPayload(order, record))));

        logRepository.save(AftersaleLog.of(IdWorker.getId(), command.tenantId(), command.shopId(),
                order.getId(), fromStatus, order.getStatus().code(),
                AftersaleOperation.TYPE_START_REFUND, OperatorType.SHOP_STAFF, command.operatorId(),
                "发起退款编排：退款单 " + result.getRefundNo()
                        + "，金额 " + record.getRefundAmount(), now));

        // 异步退款：Trade 仅受理（refundStatus=2 处理中），退款进度由 trade-refund-status-changed
        // 事件经 TradeRefundStatusConsumer 推进（成功 110 / 失败回 80），此处不再同步判终态
        if (record.getStatus() == RefundRecordStatus.SUCCESS) {
            refundProgressTxService.onRefundSuccess(command.tenantId(), result.getRefundNo());
        } else if (record.getStatus() == RefundRecordStatus.FAILED
                || record.getStatus() == RefundRecordStatus.CLOSED) {
            // 兜底：Trade 同步返回未成功（正常异步链路由事件驱动）
            refundProgressTxService.onRefundFailed(command.tenantId(), result.getRefundNo(),
                    "Trade 受理退款未成功", record.getStatus());
        }

        operationGate.markSuccess(operationId, order.getId(),
                successPayload(order, result.getRefundNo(), record.getStatus()));
        outboxImmediateTrigger.trigger();
        log.info("[AFTERSALE][REFUND] 退款编排发起 aftersaleNo={} refundNo={} refundOrderId={} "
                        + "amount={} recordStatus={} orderStatus={}", order.getAftersaleNo(),
                result.getRefundNo(), result.getRefundOrderId(), record.getRefundAmount(),
                record.getStatus().code(), order.getStatus().code());
        return order;
    }

    // ------------------------------------------------------------------
    // 构造
    // ------------------------------------------------------------------

    /**
     * 退款明细行：按 aftersale_item_id 升序（SKU + 审核通过数量）。
     */
    private List<AfterSaleRefundLineRpc> refundLines(AftersaleOrder order) {
        return order.sortedItems().stream()
                .filter(item -> nz(item.getApprovedQty()) > 0)
                .map(item -> {
                    AfterSaleRefundLineRpc line = new AfterSaleRefundLineRpc();
                    line.setSkuId(item.getSkuId());
                    line.setQuantity(item.getApprovedQty());
                    return line;
                })
                .toList();
    }

    /**
     * 退款关联明细：refundQty / refundAmount = 审核通过口径。
     */
    private List<AftersaleRefundItem> refundRecordItems(AftersaleStartRefundCommand command,
                                                        AftersaleOrder order) {
        List<AftersaleRefundItem> items = new ArrayList<>();
        for (AftersaleItem item : order.sortedItems()) {
            if (nz(item.getApprovedQty()) <= 0) {
                continue;
            }
            items.add(AftersaleRefundItem.builder()
                    .id(IdWorker.getId())
                    .tenantId(command.tenantId())
                    .shopId(command.shopId())
                    .aftersaleId(order.getId())
                    .aftersaleItemId(item.getId())
                    .refundQty(item.getApprovedQty())
                    .refundAmount(nz(item.getApprovedAmount()))
                    .build());
        }
        return items;
    }

    private static long nz(Long value) {
        return value == null ? 0L : value;
    }

    private Map<String, Object> refundCreatedPayload(AftersaleOrder order, AftersaleRefundRecord record) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("aftersaleNo", order.getAftersaleNo());
        data.put("orderNo", order.getOrderNo());
        data.put("userId", order.getUserId());
        data.put("shopId", order.getShopId());
        data.put("aftersaleStatus", order.getStatus().code());
        data.put("refundNo", record.getRefundNo());
        data.put("tradeRefundOrderId", record.getTradeRefundOrderId());
        data.put("refundAmount", record.getRefundAmount());
        data.put("refundStatus", record.getStatus().code());
        data.put("items", record.getItems().stream()
                .sorted(Comparator.comparing(AftersaleRefundItem::getAftersaleItemId))
                .map(item -> Map.of("aftersaleItemId", item.getAftersaleItemId(),
                        "refundQty", item.getRefundQty(),
                        "refundAmount", item.getRefundAmount()))
                .toList());
        return data;
    }

    private String successPayload(AftersaleOrder order, String refundNo, RefundRecordStatus status) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("aftersaleNo", order.getAftersaleNo());
        data.put("refundNo", refundNo);
        data.put("refundStatus", status.code());
        data.put("aftersaleStatus", order.getStatus().code());
        return toJson(data);
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_PAYLOAD_INVALID,
                    Map.of("rule", "payload serialize failed"));
        }
    }
}
