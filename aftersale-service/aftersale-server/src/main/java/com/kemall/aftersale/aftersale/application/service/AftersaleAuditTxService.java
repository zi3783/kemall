package com.kemall.aftersale.aftersale.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.aftersale.aftersale.application.dto.AftersaleAuditCommand;
import com.kemall.aftersale.aftersale.application.support.AftersaleOperationGate;
import com.kemall.aftersale.aftersale.domain.exception.AftersaleBusinessException;
import com.kemall.aftersale.aftersale.domain.exception.AftersaleErrorCode;
import com.kemall.aftersale.aftersale.domain.gateway.TradeAftersaleGateway;
import com.kemall.aftersale.aftersale.domain.model.AftersaleLog;
import com.kemall.aftersale.aftersale.domain.model.AftersaleOrder;
import com.kemall.aftersale.aftersale.domain.model.AftersaleStatus;
import com.kemall.aftersale.aftersale.domain.model.AftersaleType;
import com.kemall.aftersale.aftersale.domain.repository.AftersaleLogRepository;
import com.kemall.aftersale.aftersale.domain.repository.AftersaleOrderRepository;
import com.kemall.aftersale.audit.domain.model.AftersaleAuditRecord;
import com.kemall.aftersale.audit.domain.model.AuditResult;
import com.kemall.aftersale.audit.domain.repository.AuditRecordRepository;
import com.kemall.aftersale.operation.domain.model.AftersaleOperation;
import com.kemall.aftersale.operation.domain.model.OperatorType;
import com.kemall.aftersale.outbox.application.service.OutboxImmediateTrigger;
import com.kemall.aftersale.outbox.domain.model.OutboxMessage;
import com.kemall.aftersale.outbox.domain.repository.OutboxRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 售后审核本地事务（店铺端）。
 *
 * <p>事务内顺序：按单号定位 → 主单/明细行锁（固定顺序）→ 状态与轮次校验 →
 * 分支推进（通过：明细累加+状态迁移；拒绝：状态终态+Trade 释放占用）→
 * 审核记录落库 → 日志 → Outbox 事件 → 幂等成功标记（同一事务）。</p>
 *
 * <p>拒绝分支的 Trade releaseQuantity 在事务内调用（审核低频写，一致优先）：
 * RPC 失败整体回滚，可重试接管。仅退款（type=1）整单通过后的退款编排
 * 由应用层在事务提交后发起，不在本事务内。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AftersaleAuditTxService {

    private final AftersaleOrderRepository orderRepository;

    private final AftersaleLogRepository logRepository;

    private final AuditRecordRepository auditRecordRepository;

    private final TradeAftersaleGateway tradeAftersaleGateway;

    private final OutboxRepository outboxRepository;

    private final OutboxImmediateTrigger outboxImmediateTrigger;

    private final AftersaleOperationGate operationGate;

    private final ObjectMapper objectMapper;

    /**
     * 审核结果（事务执行后回传编排所需上下文）。
     */
    public record AuditOutcome(AftersaleOrder order, boolean auditCompleted) {
    }

    /**
     * 执行审核（本地事务）。
     */
    @Transactional(rollbackFor = Exception.class)
    public AuditOutcome execute(AftersaleAuditCommand command, Long operationId) {
        LocalDateTime now = LocalDateTime.now();

        // 定位 + 行锁（主单 → 明细，固定加锁顺序）
        String aftersaleNo = command.aftersaleNo();
        AftersaleOrder located = orderRepository.findByAftersaleNo(command.tenantId(), aftersaleNo)
                .orElseThrow(() -> new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_NOT_FOUND,
                        Map.of("aftersaleNo", aftersaleNo)));
        AftersaleOrder order = orderRepository.findByIdForUpdate(
                command.tenantId(), command.shopId(), located.getId())
                .orElseThrow(() -> new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_NOT_FOUND,
                        Map.of("aftersaleNo", aftersaleNo)));

        // 状态校验：仅申请中可审核
        if (order.getStatus() != AftersaleStatus.APPLYING) {
            throw new AftersaleBusinessException(AftersaleErrorCode.AUDIT_STATUS_INVALID,
                    Map.of("aftersaleNo", aftersaleNo,
                            "status", String.valueOf(order.getStatus().code())));
        }
        // 轮次校验：必须严格等于当前最大轮次 + 1
        int nextRound = auditRecordRepository.maxAuditRound(
                command.tenantId(), command.shopId(), order.getId()) + 1;
        if (command.auditRound() == null || command.auditRound() != nextRound) {
            throw new AftersaleBusinessException(AftersaleErrorCode.AUDIT_ROUND_CONFLICT,
                    Map.of("aftersaleNo", aftersaleNo,
                            "expectedRound", String.valueOf(nextRound),
                            "requestedRound", String.valueOf(command.auditRound())));
        }

        AuditResult result = AuditResult.fromCode(command.result());
        AuditOutcome outcome = switch (result) {
            case APPROVED -> doApprove(command, order, nextRound, now);
            case REJECTED -> doReject(command, order, nextRound, now);
            case null -> throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_PAYLOAD_INVALID,
                    Map.of("result", String.valueOf(command.result())));
            default -> throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_PAYLOAD_INVALID,
                    Map.of("result", String.valueOf(command.result())));
        };

        // 幂等成功标记（随本事务提交）
        operationGate.markSuccess(operationId, order.getId(), successPayload(order));
        outboxImmediateTrigger.trigger();
        return outcome;
    }

    // ------------------------------------------------------------------
    // 审核通过
    // ------------------------------------------------------------------

    private AuditOutcome doApprove(AftersaleAuditCommand command, AftersaleOrder order,
                                   int auditRound, LocalDateTime now) {
        Map<Long, Long> qtyByItemId = command.items().stream().collect(
                Collectors.toMap(AftersaleAuditCommand.Item::aftersaleItemId,
                        AftersaleAuditCommand.Item::approvedQty));
        Map<Long, Long> amountByItemId = command.items().stream()
                .filter(item -> item.approvedAmount() != null)
                .collect(Collectors.toMap(AftersaleAuditCommand.Item::aftersaleItemId,
                        AftersaleAuditCommand.Item::approvedAmount));
        long roundApprovedAmount = command.items().stream()
                .mapToLong(item -> item.approvedAmount() == null
                        ? nz(order.itemsById().get(item.aftersaleItemId()).getApplyAmount())
                        * item.approvedQty() / Math.max(1L,
                                nz(order.itemsById().get(item.aftersaleItemId()).getApplyQty()))
                        : item.approvedAmount())
                .sum();

        boolean completed = order.approveRound(qtyByItemId, amountByItemId, now);

        // type=2 整单通过：20 审核通过 → 40 等待退货
        if (completed && order.getType() == AftersaleType.RETURN_REFUND) {
            order.transitionTo(AftersaleStatus.WAIT_RETURN, now);
        }

        orderRepository.update(order);
        auditRecordRepository.save(AftersaleAuditRecord.builder()
                .id(IdWorker.getId())
                .tenantId(command.tenantId())
                .shopId(command.shopId())
                .aftersaleId(order.getId())
                .auditRound(auditRound)
                .auditResult(AuditResult.APPROVED)
                .approvedAmount(roundApprovedAmount)
                .auditorType(1)
                .auditorId(command.operatorId())
                .auditRemark(command.auditRemark())
                .createdAt(now)
                .build());
        logRepository.save(AftersaleLog.of(IdWorker.getId(), command.tenantId(), command.shopId(),
                order.getId(), AftersaleStatus.APPLYING.code(), order.getStatus().code(),
                AftersaleOperation.TYPE_AUDIT, OperatorType.SHOP_STAFF, command.operatorId(),
                auditRemark(command.auditRemark(), auditRound, completed), now));

        // 整单审核完成才发布审核通过事件（部分通过静默，售后单仍在申请中）
        if (completed) {
            outboxRepository.save(OutboxMessage.of(OutboxMessage.EVENT_AFTERSALE_APPROVED,
                    OutboxMessage.EVENT_ID_PREFIX_APPROVED + order.getAftersaleNo(),
                    command.tenantId(), command.shopId(), order.getId(), order.getAftersaleNo(),
                    toJson(approvedPayload(order, auditRound))));
        }
        log.info("[AFTERSALE] 审核通过 aftersaleNo={} round={} completed={} status={}",
                order.getAftersaleNo(), auditRound, completed, order.getStatus().code());
        return new AuditOutcome(order, completed);
    }

    // ------------------------------------------------------------------
    // 审核拒绝
    // ------------------------------------------------------------------

    private AuditOutcome doReject(AftersaleAuditCommand command, AftersaleOrder order,
                                  int auditRound, LocalDateTime now) {
        if (command.rejectReason() == null || command.rejectReason().isBlank()) {
            throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_PAYLOAD_INVALID,
                    Map.of("rule", "rejectReason required on reject"));
        }
        // 10 申请中 → 30 审核拒绝（终态）
        order.reject(command.rejectReason(), now);

        // 释放 Trade 占用（事务内 RPC，失败整体回滚可重试）
        tradeAftersaleGateway.releaseQuantity(command.tenantId(), order.getAftersaleNo());

        orderRepository.update(order);
        auditRecordRepository.save(AftersaleAuditRecord.builder()
                .id(IdWorker.getId())
                .tenantId(command.tenantId())
                .shopId(command.shopId())
                .aftersaleId(order.getId())
                .auditRound(auditRound)
                .auditResult(AuditResult.REJECTED)
                .approvedAmount(0L)
                .auditorType(1)
                .auditorId(command.operatorId())
                .auditRemark(command.auditRemark())
                .createdAt(now)
                .build());
        logRepository.save(AftersaleLog.of(IdWorker.getId(), command.tenantId(), command.shopId(),
                order.getId(), AftersaleStatus.APPLYING.code(), order.getStatus().code(),
                AftersaleOperation.TYPE_AUDIT, OperatorType.SHOP_STAFF, command.operatorId(),
                command.rejectReason(), now));

        outboxRepository.save(OutboxMessage.of(OutboxMessage.EVENT_AFTERSALE_REJECTED,
                OutboxMessage.EVENT_ID_PREFIX_REJECTED + order.getAftersaleNo(),
                command.tenantId(), command.shopId(), order.getId(), order.getAftersaleNo(),
                toJson(rejectedPayload(order, auditRound))));
        log.info("[AFTERSALE] 审核拒绝 aftersaleNo={} round={} reason={}",
                order.getAftersaleNo(), auditRound, command.rejectReason());
        return new AuditOutcome(order, true);
    }

    // ------------------------------------------------------------------
    // 辅助
    // ------------------------------------------------------------------

    private String auditRemark(String remark, int round, boolean completed) {
        String prefix = "第 " + round + " 轮审核通过" + (completed ? "（整单完成）" : "（部分通过）");
        return remark == null || remark.isBlank() ? prefix : prefix + "：" + remark;
    }

    private String successPayload(AftersaleOrder order) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("aftersaleNo", order.getAftersaleNo());
        data.put("aftersaleId", order.getId());
        data.put("status", order.getStatus().code());
        return toJson(data);
    }

    private Map<String, Object> approvedPayload(AftersaleOrder order, int auditRound) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("aftersaleNo", order.getAftersaleNo());
        data.put("orderNo", order.getOrderNo());
        data.put("orderId", order.getOrderId());
        data.put("userId", order.getUserId());
        data.put("shopId", order.getShopId());
        data.put("type", order.getType().code());
        data.put("status", order.getStatus().code());
        data.put("currency", order.getCurrency());
        data.put("approvedAmount", order.getApprovedAmount());
        data.put("auditRound", auditRound);
        data.put("items", order.sortedItems().stream()
                .map(item -> Map.of("aftersaleItemId", item.getId(),
                        "orderItemId", item.getOrderItemId(),
                        "skuId", item.getSkuId(),
                        "approvedQty", item.getApprovedQty(),
                        "approvedAmount", item.getApprovedAmount()))
                .toList());
        return data;
    }

    private Map<String, Object> rejectedPayload(AftersaleOrder order, int auditRound) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("aftersaleNo", order.getAftersaleNo());
        data.put("orderNo", order.getOrderNo());
        data.put("orderId", order.getOrderId());
        data.put("userId", order.getUserId());
        data.put("shopId", order.getShopId());
        data.put("type", order.getType().code());
        data.put("status", order.getStatus().code());
        data.put("rejectReason", order.getRejectReason());
        data.put("auditRound", auditRound);
        return data;
    }

    private static long nz(Long value) {
        return value == null ? 0L : value;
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
