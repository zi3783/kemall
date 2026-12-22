package com.kemall.aftersale.aftersale.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.aftersale.aftersale.application.dto.AftersaleInspectCommand;
import com.kemall.aftersale.aftersale.application.support.AftersaleOperationGate;
import com.kemall.aftersale.aftersale.domain.exception.AftersaleBusinessException;
import com.kemall.aftersale.aftersale.domain.exception.AftersaleErrorCode;
import com.kemall.aftersale.aftersale.domain.gateway.InventoryAftersaleGateway;
import com.kemall.aftersale.aftersale.domain.model.AftersaleItem;
import com.kemall.aftersale.aftersale.domain.model.AftersaleLog;
import com.kemall.aftersale.aftersale.domain.model.AftersaleOrder;
import com.kemall.aftersale.aftersale.domain.model.AftersaleStatus;
import com.kemall.aftersale.aftersale.domain.repository.AftersaleLogRepository;
import com.kemall.aftersale.aftersale.domain.repository.AftersaleOrderRepository;
import com.kemall.aftersale.inspection.domain.model.AftersaleInspection;
import com.kemall.aftersale.inspection.domain.model.AftersaleInspectionItem;
import com.kemall.aftersale.inspection.domain.model.InspectionStatus;
import com.kemall.aftersale.inspection.domain.repository.InspectionRepository;
import com.kemall.aftersale.operation.domain.model.AftersaleOperation;
import com.kemall.aftersale.operation.domain.model.OperatorType;
import com.kemall.aftersale.outbox.application.service.OutboxImmediateTrigger;
import com.kemall.aftersale.outbox.domain.model.OutboxMessage;
import com.kemall.aftersale.outbox.domain.repository.OutboxRepository;
import com.kemall.aftersale.shipment.domain.model.ReturnShipment;
import com.kemall.aftersale.shipment.domain.model.ReturnShipmentStatus;
import com.kemall.aftersale.shipment.domain.repository.ReturnShipmentRepository;
import com.kemall.aftersale.stock.domain.model.AftersaleInventoryRecord;
import com.kemall.aftersale.stock.domain.model.InventoryOperationType;
import com.kemall.aftersale.stock.domain.model.InventoryRecordStatus;
import com.kemall.aftersale.stock.domain.repository.AftersaleInventoryRecordRepository;
import com.kemall.inventory.api.rpc.dto.StockAftersaleInboundLineRpc;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 验收登记本地事务（店铺端，按包裹）。
 *
 * <p>事务内顺序：按包裹单号定位 → 主单/明细行锁 → 包裹行锁（固定顺序）→
 * 归属与状态校验（主单 60 待验收、包裹 30 已签收）→ 明细数量校验 →
 * 验收记录落库 → 通过数量触发 Inventory 入库（事务内 RPC，失败整体回滚可重试，
 * 幂等键保证续跑不重复入库）→ 主单状态推进 → 日志/Outbox → 幂等成功标记。</p>
 *
 * <p>验收口径：received = accepted + rejected（应用校验 + DB CHECK 双保险）；
 * 单轮签收数不超过该明细在本包裹的寄回数量；同一明细入库幂等键粒度为
 * {@code AFTERSALE-INBOUND:{aftersaleNo}:{aftersaleItemId}}，故已入库明细
 * 不允许再次登记（重新验收仅可修正未入库明细的结论）。</p>
 *
 * <p>主单推进：仅当全部未取消包裹均存在结论轮次时才迁移——存在累计通过数量
 * 则 60→80 处理中，否则（全部拒收）60→70 验收不通过；仍有包裹在途/待验收时
 * 主单保持 60。每轮验收均发布 INSPECTED 事件（eventId 含轮次，结论出具即通知）。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AftersaleInspectTxService {

    private final AftersaleOrderRepository orderRepository;

    private final AftersaleLogRepository logRepository;

    private final ReturnShipmentRepository shipmentRepository;

    private final InspectionRepository inspectionRepository;

    private final AftersaleInventoryRecordRepository inventoryRecordRepository;

    private final InventoryAftersaleGateway inventoryAftersaleGateway;

    private final OutboxRepository outboxRepository;

    private final OutboxImmediateTrigger outboxImmediateTrigger;

    private final AftersaleOperationGate operationGate;

    private final ObjectMapper objectMapper;

    /**
     * 验收结果（事务执行后回传编排所需上下文）。
     */
    public record InspectionOutcome(AftersaleInspection inspection, AftersaleOrder order) {
    }

    /**
     * 执行验收登记（本地事务）。
     */
    @Transactional(rollbackFor = Exception.class)
    public InspectionOutcome execute(AftersaleInspectCommand command, Long operationId) {
        LocalDateTime now = LocalDateTime.now();

        // 定位包裹（防越权枚举：店铺不匹配按不存在处理）
        ReturnShipment shipment = shipmentRepository.findByReturnNo(command.tenantId(), command.returnNo())
                .orElseThrow(() -> new AftersaleBusinessException(AftersaleErrorCode.SHIPMENT_NOT_FOUND,
                        Map.of("returnNo", command.returnNo())));
        if (!shipment.getShopId().equals(command.shopId())) {
            throw new AftersaleBusinessException(AftersaleErrorCode.SHIPMENT_NOT_FOUND,
                    Map.of("returnNo", command.returnNo()));
        }

        // 行锁（固定顺序：主单+明细 → 包裹）
        AftersaleOrder order = orderRepository.findByIdForUpdate(command.tenantId(), command.shopId(),
                shipment.getAftersaleId()).orElseThrow(() -> new AftersaleBusinessException(
                AftersaleErrorCode.AFTERSALE_NOT_FOUND,
                Map.of("returnNo", command.returnNo())));
        shipment = shipmentRepository.findByIdForUpdate(command.tenantId(), command.shopId(),
                shipment.getId()).orElseThrow(() -> new AftersaleBusinessException(
                AftersaleErrorCode.SHIPMENT_NOT_FOUND, Map.of("returnNo", command.returnNo())));

        // 状态校验：主单须待验收（60）、包裹须已签收（30，签收 ≠ 验收）
        if (order.getStatus() != AftersaleStatus.WAIT_INSPECTION) {
            throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_STATUS_INVALID,
                    Map.of("aftersaleNo", order.getAftersaleNo(),
                            "status", String.valueOf(order.getStatus().code())));
        }
        if (shipment.getStatus() != ReturnShipmentStatus.SIGNED) {
            throw new AftersaleBusinessException(AftersaleErrorCode.INSPECTION_STATUS_INVALID,
                    Map.of("returnNo", command.returnNo(),
                            "status", String.valueOf(shipment.getStatus().code())));
        }

        // 轮次校验：必须严格等于当前包裹最大轮次 + 1（uk_inspection_round 兜底并发）
        int nextRound = inspectionRepository.maxInspectionRound(command.tenantId(), command.shopId(),
                shipment.getId()) + 1;
        if (command.inspectionRound() == null || command.inspectionRound() != nextRound) {
            throw new AftersaleBusinessException(AftersaleErrorCode.INSPECTION_ROUND_CONFLICT,
                    Map.of("returnNo", command.returnNo(),
                            "expectedRound", String.valueOf(nextRound),
                            "requestedRound", String.valueOf(command.inspectionRound())));
        }

        // 明细校验（行锁下）：本包裹历史签收累计 / 售后单全局历史验收通过累计
        Map<Long, Long> returnQtyByItemId = shipmentItemQty(shipment);
        Map<Long, Long> shipmentReceived = receivedByItemId(inspectionRepository
                .findByShipment(command.tenantId(), command.shopId(), shipment.getId()).stream()
                .flatMap(i -> i.getItems().stream()).toList());
        Map<Long, Long> globalAccepted = acceptedByItemId(inspectionRepository.findItemsByAftersale(
                command.tenantId(), command.shopId(), order.getId()));

        AftersaleInspection inspection = AftersaleInspection.builder()
                .id(IdWorker.getId())
                .tenantId(command.tenantId())
                .shopId(command.shopId())
                .aftersaleId(order.getId())
                .returnShipmentId(shipment.getId())
                .inspectionRound(nextRound)
                .status(InspectionStatus.INSPECTING)
                .inspectorId(command.operatorId())
                .inspectorType(1)
                .remark(command.remark())
                .items(new ArrayList<>())
                .build();
        long roundAccepted = 0L;
        for (AftersaleInspectCommand.Item line : command.items()) {
            if (line.aftersaleItemId() <= 0) {
                throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_ITEM_INVALID,
                        Map.of("aftersaleItemId", String.valueOf(line.aftersaleItemId())));
            }
            Long packageQty = returnQtyByItemId.get(line.aftersaleItemId());
            if (packageQty == null) {
                // 明细不属于本包裹（跨包裹错登记）
                throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_ITEM_INVALID,
                        Map.of("aftersaleItemId", String.valueOf(line.aftersaleItemId()),
                                "returnNo", command.returnNo()));
            }
            // 已入库明细不可重复登记（入库幂等键 aftersaleItemId 粒度，仅一次成功）
            if (globalAccepted.getOrDefault(line.aftersaleItemId(), 0L) > 0
                    && (line.acceptedQty() > 0 || line.rejectedQty() > 0)) {
                throw new AftersaleBusinessException(AftersaleErrorCode.INSPECTION_QTY_INVALID,
                        Map.of("rule", "item already inspected & inbound",
                                "aftersaleItemId", String.valueOf(line.aftersaleItemId())));
            }
            // 单轮签收数不超过本包裹该明细寄回数量（签收累计口径）
            long received = shipmentReceived.getOrDefault(line.aftersaleItemId(), 0L) + line.receivedQty();
            if (received > packageQty) {
                throw new AftersaleBusinessException(AftersaleErrorCode.INSPECTION_QTY_INVALID,
                        Map.of("rule", "received qty exceeds returned qty of this package",
                                "aftersaleItemId", String.valueOf(line.aftersaleItemId()),
                                "packageQty", String.valueOf(packageQty),
                                "receivedQty", String.valueOf(line.receivedQty())));
            }
            AftersaleInspectionItem item = AftersaleInspectionItem.builder()
                    .id(IdWorker.getId())
                    .tenantId(command.tenantId())
                    .shopId(command.shopId())
                    .aftersaleId(order.getId())
                    .inspectionId(inspection.getId())
                    .aftersaleItemId(line.aftersaleItemId())
                    .createdAt(now)
                    .build();
            item.fillResult(line.receivedQty(), line.acceptedQty(), line.rejectedQty(),
                    line.rejectedQty() > 0 ? line.rejectReasonCode() : null,
                    line.rejectedQty() > 0 ? line.rejectReason() : null);
            inspection.getItems().add(item);
            roundAccepted += line.acceptedQty();
        }
        if (inspection.getItems().isEmpty()) {
            throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_PAYLOAD_INVALID,
                    Map.of("rule", "inspection items 1..100 required"));
        }
        inspection.fillResult(now);

        // 验收记录落库（记录 + 明细按 aftersale_item_id 升序）
        inspectionRepository.save(inspection);

        // 通过数量触发退货入库（事务内 RPC：失败整体回滚，幂等键续跑不重复入库）
        inboundAcceptedItems(command, order, inspection, now);

        // 主单推进（全部未取消包裹均有验收结论时 60 → 80 / 70，否则保持 60）
        int fromStatus = order.getStatus().code();
        advanceOrder(command, order, now);

        // 每轮验收均发布事件（结论出具即通知，eventId 含轮次）与操作日志
        outboxRepository.save(OutboxMessage.of(OutboxMessage.EVENT_AFTERSALE_INSPECTED,
                OutboxMessage.EVENT_ID_PREFIX_INSPECTED + order.getAftersaleNo()
                        + ":" + command.returnNo() + ":" + nextRound,
                command.tenantId(), command.shopId(), order.getId(), order.getAftersaleNo(),
                toJson(inspectedPayload(order, inspection))));
        logRepository.save(AftersaleLog.of(IdWorker.getId(), command.tenantId(), command.shopId(),
                order.getId(), fromStatus, order.getStatus().code(), AftersaleOperation.TYPE_INSPECT,
                OperatorType.SHOP_STAFF, command.operatorId(),
                inspectRemark(inspection), now));

        operationGate.markSuccess(operationId, order.getId(),
                successPayload(order, inspection, command.returnNo()));
        outboxImmediateTrigger.trigger();
        log.info("[AFTERSALE] 验收登记 aftersaleNo={} returnNo={} round={} accepted={} rejected={} orderStatus={}",
                order.getAftersaleNo(), command.returnNo(), nextRound, roundAccepted,
                roundAcceptedAndRejectedDiff(inspection), order.getStatus().code());
        return new InspectionOutcome(inspection, order);
    }

    // ------------------------------------------------------------------
    // 入库与主单推进
    // ------------------------------------------------------------------

    /**
     * 通过数量触发 Inventory 入库：逐明细按 aftersale_item_id 升序调用
     * （幂等键 AFTERSALE-INBOUND:{aftersaleNo}:{aftersaleItemId}），留痕
     * aftersale_inventory_record（uk inventory_operation_no 兜底防重复）。
     */
    private void inboundAcceptedItems(AftersaleInspectCommand command, AftersaleOrder order,
                                      AftersaleInspection inspection, LocalDateTime now) {
        Map<Long, AftersaleItem> aftersaleItemsById = order.itemsById();
        for (AftersaleInspectionItem item : inspection.getItems().stream()
                .filter(i -> i.getAcceptedQty() != null && i.getAcceptedQty() > 0)
                .sorted(Comparator.comparing(AftersaleInspectionItem::getAftersaleItemId))
                .toList()) {
            AftersaleItem aftersaleItem = aftersaleItemsById.get(item.getAftersaleItemId());
            if (aftersaleItem == null || aftersaleItem.getSkuId() == null) {
                throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_ITEM_INVALID,
                        Map.of("aftersaleItemId", String.valueOf(item.getAftersaleItemId())));
            }
            String idempotencyKey = "AFTERSALE-INBOUND:" + order.getAftersaleNo()
                    + ":" + item.getAftersaleItemId();
            StockAftersaleInboundLineRpc inboundLine = new StockAftersaleInboundLineRpc();
            inboundLine.setSkuId(aftersaleItem.getSkuId());
            inboundLine.setQuantity(item.getAcceptedQty());
            var result = inventoryAftersaleGateway.aftersaleInbound(idempotencyKey,
                    command.tenantId(), command.shopId(), order.getAftersaleNo(), inboundLine);
            if (result == null || result.getOperationNo() == null || result.getOperationNo().isBlank()) {
                throw new AftersaleBusinessException(AftersaleErrorCode.INBOUND_RPC_FAILED,
                        Map.of("aftersaleNo", order.getAftersaleNo(),
                                "aftersaleItemId", String.valueOf(item.getAftersaleItemId()),
                                "reason", "empty operationNo"));
            }
            AftersaleInventoryRecord record = AftersaleInventoryRecord.builder()
                    .id(IdWorker.getId())
                    .tenantId(command.tenantId())
                    .shopId(command.shopId())
                    .aftersaleId(order.getId())
                    .aftersaleItemId(item.getAftersaleItemId())
                    .operationType(InventoryOperationType.RETURN_INBOUND)
                    .skuId(aftersaleItem.getSkuId())
                    .quantity(item.getAcceptedQty())
                    .status(InventoryRecordStatus.PENDING)
                    .createdAt(now)
                    .build();
            record.markSuccess(result.getOperationNo(), result.getWarehouseId(),
                    result.getStockOwnerShopId(), now);
            inventoryRecordRepository.save(record);
            log.info("[AFTERSALE] 验收入库 aftersaleNo={} itemId={} sku={} qty={} operationNo={}",
                    order.getAftersaleNo(), item.getAftersaleItemId(), aftersaleItem.getSkuId(),
                    item.getAcceptedQty(), result.getOperationNo());
        }
    }

    /**
     * 主单推进：全部未取消包裹均有验收结论时，按累计通过数量迁移 80 / 70；
     * 仍有包裹在途或待验收时主单保持 60。
     */
    private void advanceOrder(AftersaleInspectCommand command, AftersaleOrder order, LocalDateTime now) {
        boolean allInspected = shipmentRepository.findByAftersale(command.tenantId(), command.shopId(),
                        order.getId()).stream()
                .filter(s -> s.getStatus() != ReturnShipmentStatus.CANCELLED)
                .allMatch(s -> inspectionRepository.findByShipment(command.tenantId(), command.shopId(),
                        s.getId()).stream().anyMatch(i ->
                        i.getStatus() != null && i.getStatus().isFinished()));
        if (!allInspected) {
            log.info("[AFTERSALE] 验收暂不推进主单（仍有包裹待验收）aftersaleNo={}", order.getAftersaleNo());
            return;
        }
        // 全部验收完：存在累计通过（含本轮，同事务可见）→ 80 处理中；否则 → 70 验收不通过
        long totalAccepted = acceptedByItemId(inspectionRepository.findItemsByAftersale(
                command.tenantId(), command.shopId(), order.getId())).values().stream()
                .mapToLong(Long::longValue).sum();
        AftersaleStatus target = totalAccepted > 0
                ? AftersaleStatus.PROCESSING
                : AftersaleStatus.INSPECTION_REJECTED;
        order.transitionTo(target, now);
        orderRepository.update(order);
    }

    // ------------------------------------------------------------------
    // 汇总与构造
    // ------------------------------------------------------------------

    private Map<Long, Long> shipmentItemQty(ReturnShipment shipment) {
        Map<Long, Long> qty = new HashMap<>();
        shipment.getItems().forEach(item -> qty.merge(item.getAftersaleItemId(),
                item.getReturnQty() == null ? 0L : item.getReturnQty(), Long::sum));
        return qty;
    }

    private Map<Long, Long> receivedByItemId(List<AftersaleInspectionItem> items) {
        Map<Long, Long> received = new HashMap<>();
        items.forEach(item -> received.merge(item.getAftersaleItemId(),
                item.getReceivedQty() == null ? 0L : item.getReceivedQty(), Long::sum));
        return received;
    }

    private Map<Long, Long> acceptedByItemId(List<AftersaleInspectionItem> items) {
        Map<Long, Long> accepted = new HashMap<>();
        items.forEach(item -> accepted.merge(item.getAftersaleItemId(),
                item.getAcceptedQty() == null ? 0L : item.getAcceptedQty(), Long::sum));
        return accepted;
    }

    private long roundAcceptedAndRejectedDiff(AftersaleInspection inspection) {
        return inspection.getItems().stream()
                .mapToLong(i -> (i.getRejectedQty() == null ? 0L : i.getRejectedQty())).sum();
    }

    private String inspectRemark(AftersaleInspection inspection) {
        long accepted = inspection.getItems().stream()
                .mapToLong(i -> i.getAcceptedQty() == null ? 0L : i.getAcceptedQty()).sum();
        long rejected = inspection.getItems().stream()
                .mapToLong(i -> i.getRejectedQty() == null ? 0L : i.getRejectedQty()).sum();
        return "验收第 " + inspection.getInspectionRound() + " 轮：通过 " + accepted
                + " 件，拒收 " + rejected + " 件";
    }

    private Map<String, Object> inspectedPayload(AftersaleOrder order, AftersaleInspection inspection) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("aftersaleNo", order.getAftersaleNo());
        data.put("orderNo", order.getOrderNo());
        data.put("userId", order.getUserId());
        data.put("shopId", order.getShopId());
        data.put("aftersaleStatus", order.getStatus().code());
        data.put("returnShipmentId", inspection.getReturnShipmentId());
        data.put("inspectionRound", inspection.getInspectionRound());
        data.put("inspectionStatus", inspection.getStatus().code());
        data.put("inspectedAt", inspection.getInspectedAt() == null
                ? null : inspection.getInspectedAt().toString());
        data.put("items", inspection.getItems().stream()
                .map(item -> Map.of("aftersaleItemId", item.getAftersaleItemId(),
                        "receivedQty", item.getReceivedQty(),
                        "acceptedQty", item.getAcceptedQty(),
                        "rejectedQty", item.getRejectedQty()))
                .toList());
        return data;
    }

    private String successPayload(AftersaleOrder order, AftersaleInspection inspection, String returnNo) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("aftersaleNo", order.getAftersaleNo());
        data.put("returnNo", returnNo);
        data.put("inspectionId", inspection.getId());
        data.put("inspectionRound", inspection.getInspectionRound());
        data.put("status", inspection.getStatus().code());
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
