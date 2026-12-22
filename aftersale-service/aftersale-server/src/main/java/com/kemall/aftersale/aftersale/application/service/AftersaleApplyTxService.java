package com.kemall.aftersale.aftersale.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.aftersale.aftersale.application.dto.AftersaleApplyCommand;
import com.kemall.aftersale.aftersale.application.support.AftersaleOperationGate;
import com.kemall.aftersale.aftersale.controller.dto.AftersaleApplyResp;
import com.kemall.aftersale.aftersale.domain.model.AftersaleItem;
import com.kemall.aftersale.aftersale.domain.model.AftersaleLog;
import com.kemall.aftersale.aftersale.domain.model.AftersaleOrder;
import com.kemall.aftersale.aftersale.domain.model.AftersaleType;
import com.kemall.aftersale.aftersale.domain.repository.AftersaleLogRepository;
import com.kemall.aftersale.aftersale.domain.repository.AftersaleOrderRepository;
import com.kemall.aftersale.aftersale.domain.exception.AftersaleBusinessException;
import com.kemall.aftersale.aftersale.domain.exception.AftersaleErrorCode;
import com.kemall.aftersale.operation.domain.model.AftersaleOperation;
import com.kemall.aftersale.operation.domain.model.OperatorType;
import com.kemall.aftersale.outbox.application.service.OutboxImmediateTrigger;
import com.kemall.aftersale.outbox.domain.model.OutboxMessage;
import com.kemall.aftersale.outbox.domain.repository.OutboxRepository;
import com.kemall.trade.api.rpc.dto.AfterSaleSnapshotItemRpc;
import com.kemall.trade.api.rpc.dto.AfterSaleSnapshotRpc;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 售后申请本地事务落库（与编排服务分离，保证事务边界）。
 *
 * <p>事务内顺序：同售后单号自愈检查 → 明细快照映射与金额分摊 → 建售后单 →
 * 写状态日志 → 写 Outbox 事件 → 幂等记录标记成功（同一事务提交）。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AftersaleApplyTxService {

    private final AftersaleOrderRepository orderRepository;

    private final AftersaleLogRepository logRepository;

    private final OutboxRepository outboxRepository;

    private final OutboxImmediateTrigger outboxImmediateTrigger;

    private final AftersaleOperationGate operationGate;

    private final ObjectMapper objectMapper;

    /**
     * 建单落库（本地事务）：Trade 占用已在事务外完成，失败时整体回滚，
     * 占用由接管重试按原售后单号幂等续跑。
     */
    @Transactional(rollbackFor = Exception.class)
    public AftersaleApplyResp persist(AftersaleApplyCommand command, String aftersaleNo,
                                      AfterSaleSnapshotRpc snapshot, Long operationId) {
        LocalDateTime now = LocalDateTime.now();

        // 自愈：上次执行已完成建单但成功标记未落（崩溃窗口），直接收尾返回
        var existing = orderRepository.findByAftersaleNo(command.tenantId(), aftersaleNo);
        if (existing.isPresent()) {
            AftersaleOrder order = existing.get();
            operationGate.markSuccess(operationId, order.getId(), successPayload(order));
            log.info("[AFTERSALE] 售后申请幂等自愈 aftersaleNo={}", aftersaleNo);
            return toResp(order);
        }

        AftersaleOrder order = AftersaleOrder.apply(IdWorker.getId(), command.tenantId(), command.shopId(),
                aftersaleNo, snapshot.getOrderId(), snapshot.getOrderNo(), snapshot.getUserId(),
                snapshot.getCurrency(), resolveType(command), command.reasonCode(), command.reasonDesc(),
                buildItems(command, snapshot, now), now);
        orderRepository.save(order);

        logRepository.save(AftersaleLog.of(IdWorker.getId(), command.tenantId(), command.shopId(),
                order.getId(), null, order.getStatus().code(),
                AftersaleOperation.TYPE_APPLY, OperatorType.CONSUMER, command.userId(),
                command.reasonDesc(), now));

        outboxRepository.save(OutboxMessage.of(OutboxMessage.EVENT_AFTERSALE_APPLIED,
                OutboxMessage.EVENT_ID_PREFIX_APPLIED + aftersaleNo,
                command.tenantId(), command.shopId(), order.getId(), aftersaleNo,
                toJson(appliedPayload(order))));

        operationGate.markSuccess(operationId, order.getId(), successPayload(order));

        outboxImmediateTrigger.trigger();
        log.info("[AFTERSALE] 售后申请完成 aftersaleNo={} orderNo={} type={} applyAmount={} items={}",
                aftersaleNo, order.getOrderNo(), order.getType().code(), order.getApplyAmount(),
                order.getItems().size());
        return toResp(order);
    }

    // ------------------------------------------------------------------
    // 明细映射与金额分摊
    // ------------------------------------------------------------------

    /**
     * 快照明细映射为售后明细：金额按实付金额比例分摊
     * （apply_amount = payable_amount × 申请数量 ÷ 购买数量，整除；全额申请时精确等于实付）。
     */
    private List<AftersaleItem> buildItems(AftersaleApplyCommand command, AfterSaleSnapshotRpc snapshot,
                                           LocalDateTime now) {
        Map<Long, AfterSaleSnapshotItemRpc> snapshotByItem = snapshot.getItems().stream()
                .collect(Collectors.toMap(AfterSaleSnapshotItemRpc::getOrderItemId, Function.identity()));
        List<AftersaleItem> items = new ArrayList<>(command.items().size());
        for (AftersaleApplyCommand.Item line : command.items()) {
            AfterSaleSnapshotItemRpc item = snapshotByItem.get(line.orderItemId());
            long applyAmount = item.getPayableAmount() * line.quantity() / item.getQuantity();
            items.add(AftersaleItem.builder()
                    .id(IdWorker.getId())
                    .tenantId(command.tenantId())
                    .shopId(command.shopId())
                    .orderItemId(item.getOrderItemId())
                    .skuId(item.getSkuId())
                    .productName(item.getProductName())
                    .skuName(item.getSkuName())
                    .skuImage(item.getMainImage())
                    .unitPrice(item.getUnitPrice())
                    .originalAmount(item.getOriginalAmount())
                    .discountAmount(item.getDiscountAmount())
                    .payableAmount(item.getPayableAmount())
                    .applyQty(line.quantity())
                    .approvedQty(0L)
                    .refundingQty(0L)
                    .refundedQty(0L)
                    .applyAmount(applyAmount)
                    .approvedAmount(0L)
                    .refundingAmount(0L)
                    .refundedAmount(0L)
                    .createdAt(now)
                    .updatedAt(now)
                    .build());
        }
        return items;
    }

    private AftersaleType resolveType(AftersaleApplyCommand command) {
        AftersaleType type = AftersaleType.fromCode(command.type());
        if (type == null) {
            throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_PAYLOAD_INVALID,
                    Map.of("type", String.valueOf(command.type())));
        }
        return type;
    }

    // ------------------------------------------------------------------
    // 结果与载荷
    // ------------------------------------------------------------------

    public AftersaleApplyResp toResp(AftersaleOrder order) {
        List<AftersaleApplyResp.Item> items = order.sortedItems().stream()
                .map(item -> new AftersaleApplyResp.Item(item.getOrderItemId(), item.getSkuId(),
                        item.getProductName(), item.getSkuName(), item.getSkuImage(),
                        item.getApplyQty(), item.getApplyAmount()))
                .toList();
        return new AftersaleApplyResp(order.getAftersaleNo(), order.getOrderNo(),
                order.getType().code(), order.getStatus().code(), order.getCurrency(),
                order.getApplyAmount(), order.getAppliedAt(), items);
    }

    private String successPayload(AftersaleOrder order) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("aftersaleNo", order.getAftersaleNo());
        data.put("aftersaleId", order.getId());
        data.put("status", order.getStatus().code());
        data.put("applyAmount", order.getApplyAmount());
        return toJson(data);
    }

    private Map<String, Object> appliedPayload(AftersaleOrder order) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("aftersaleNo", order.getAftersaleNo());
        data.put("orderNo", order.getOrderNo());
        data.put("orderId", order.getOrderId());
        data.put("userId", order.getUserId());
        data.put("shopId", order.getShopId());
        data.put("type", order.getType().code());
        data.put("status", order.getStatus().code());
        data.put("currency", order.getCurrency());
        data.put("applyAmount", order.getApplyAmount());
        data.put("reasonCode", order.getReasonCode());
        data.put("reasonDesc", order.getReasonDesc());
        data.put("items", order.sortedItems().stream()
                .map(item -> Map.of("orderItemId", item.getOrderItemId(),
                        "skuId", item.getSkuId(),
                        "applyQty", item.getApplyQty(),
                        "applyAmount", item.getApplyAmount()))
                .toList());
        return data;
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
