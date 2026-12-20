package com.kemall.fulfill.fulfillment.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.common.contract.util.Digests;
import com.kemall.fulfill.fulfillment.application.dto.ShipmentCreateCommand;
import com.kemall.fulfill.fulfillment.domain.exception.FulfillBusinessException;
import com.kemall.fulfill.fulfillment.domain.exception.FulfillErrorCode;
import com.kemall.fulfill.fulfillment.domain.model.FulfillmentOrder;
import com.kemall.fulfill.fulfillment.domain.model.FulfillmentOrderItem;
import com.kemall.fulfill.fulfillment.domain.model.FulfillmentStatus;
import com.kemall.fulfill.fulfillment.domain.model.Shipment;
import com.kemall.fulfill.fulfillment.domain.model.ShipmentItem;
import com.kemall.fulfill.fulfillment.domain.model.ShipmentOperation;
import com.kemall.fulfill.fulfillment.domain.model.ShipmentOperationStatus;
import com.kemall.fulfill.fulfillment.domain.model.ShipmentOperationType;
import com.kemall.fulfill.fulfillment.domain.model.ShipmentStatus;
import com.kemall.fulfill.fulfillment.domain.repository.FulfillmentOrderRepository;
import com.kemall.fulfill.fulfillment.domain.repository.ShipmentOperationRepository;
import com.kemall.fulfill.fulfillment.domain.repository.ShipmentRepository;
import com.kemall.fulfill.outbox.application.service.OutboxImmediateTrigger;
import com.kemall.fulfill.outbox.domain.model.OutboxMessage;
import com.kemall.fulfill.outbox.domain.repository.OutboxRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 创建发货单应用服务（店铺端发货 / 拆包）。
 *
 * <p>事务内顺序：锁履约单 → 幂等键裁决 → 校验明细与数量 → 写操作记录 → 写包裹与包裹明细
 * → 更新履约进度与状态 → 写 Outbox 事件。包裹数量计入 shipped_quantity（已分配给包裹），
 * 存在 20 待发货包裹时履约单停留在 20 处理中。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ShipmentCreateAppService {

    /** 发货单号前缀（SH + 雪花ID） */
    private static final String SHIPMENT_NO_PREFIX = "SH";

    /** 幂等记录类型：创建包裹 */
    private static final ShipmentOperationType OPERATION_TYPE = ShipmentOperationType.CREATE_SHIPMENT;

    private final FulfillmentOrderRepository fulfillmentOrderRepository;

    private final ShipmentRepository shipmentRepository;

    private final ShipmentOperationRepository shipmentOperationRepository;

    private final OutboxRepository outboxRepository;

    private final OutboxImmediateTrigger outboxImmediateTrigger;

    private final ObjectMapper objectMapper;

    /**
     * 创建发货单（幂等：同 key 同参重放返回既有包裹，同 key 异参直接拒绝）。
     */
    @Transactional(rollbackFor = Exception.class)
    public Shipment create(ShipmentCreateCommand command) {
        String requestHash = requestHash(command);
        FulfillmentOrder order = fulfillmentOrderRepository.findByFulfillmentNoForUpdate(
                        command.tenantId(), command.shopId(), command.fulfillmentNo())
                .orElseThrow(() -> new FulfillBusinessException(FulfillErrorCode.FULFILLMENT_NOT_FOUND,
                        Map.of("fulfillmentNo", command.fulfillmentNo())));

        var existing = shipmentOperationRepository.findByKey(command.tenantId(), OPERATION_TYPE.code(),
                command.idempotencyKey());
        if (existing.isPresent()) {
            return replay(existing.get(), requestHash, command, order);
        }

        validateOrder(order);
        Map<Long, Long> allocations = validateItems(order, command);
        Shipment shipment = buildShipment(order, command, allocations);

        ShipmentOperation operation = ShipmentOperation.start(IdWorker.getId(), command.tenantId(),
                command.shopId(), OPERATION_TYPE, command.idempotencyKey(), requestHash, order.getId());
        try {
            shipmentOperationRepository.save(operation);
        } catch (DuplicateKeyException e) {
            // 并发使用了同一个幂等键：另一请求已开始处理
            throw new FulfillBusinessException(FulfillErrorCode.SHIPMENT_OPERATION_IN_PROGRESS,
                    Map.of("idempotencyKey", command.idempotencyKey()));
        }

        try {
            shipmentRepository.save(shipment);
        } catch (DuplicateKeyException e) {
            // uk_tenant_carrier_tracking 兜底：运单号已被占用
            throw new FulfillBusinessException(FulfillErrorCode.SHIPMENT_TRACKING_DUPLICATED,
                    Map.of("carrierCode", String.valueOf(shipment.getCarrierCode()),
                            "trackingNo", String.valueOf(shipment.getTrackingNo())));
        }

        applyProgress(order, allocations);
        operation.markSuccess(shipment.getId(), toJson(snapshot(shipment, order)));
        shipmentOperationRepository.update(operation);
        appendOutbox(order, shipment);
        outboxImmediateTrigger.trigger();
        log.info("[FULFILL] 发货单创建完成 fulfillmentNo={} shipmentNo={} status={} quantity={}",
                order.getFulfillmentNo(), shipment.getShipmentNo(),
                shipment.getStatus().code(), shipment.totalQuantity());
        return shipment;
    }

    // ------------------------------------------------------------------
    // 校验
    // ------------------------------------------------------------------

    /**
     * 履约单状态与地址快照校验：只有待履约/处理中/部分发货可以继续建包裹。
     */
    private void validateOrder(FulfillmentOrder order) {
        FulfillmentStatus status = order.getStatus();
        if (status != FulfillmentStatus.PENDING && status != FulfillmentStatus.PROCESSING
                && status != FulfillmentStatus.PARTIALLY_SHIPPED) {
            throw new FulfillBusinessException(FulfillErrorCode.FULFILLMENT_STATUS_INVALID,
                    Map.of("fulfillmentNo", order.getFulfillmentNo(),
                            "status", String.valueOf(status == null ? null : status.code())));
        }
        if (order.getReceiver() == null) {
            // 发货必须有收货地址快照：历史订单缺少快照时先补录，绝不回查用户当前默认地址
            throw new FulfillBusinessException(FulfillErrorCode.FULFILLMENT_RECEIVER_REQUIRED,
                    Map.of("fulfillmentNo", order.getFulfillmentNo()));
        }
    }

    /**
     * 明细与数量校验，返回 orderItemId → 本次发货数量（稳定升序）。
     */
    private Map<Long, Long> validateItems(FulfillmentOrder order, ShipmentCreateCommand command) {
        if (command.items() == null || command.items().isEmpty()) {
            throw new FulfillBusinessException(FulfillErrorCode.SHIPMENT_ITEM_INVALID,
                    Map.of("rule", "items required", "fulfillmentNo", order.getFulfillmentNo()));
        }
        Map<Long, FulfillmentOrderItem> byOrderItemId = order.getItems().stream()
                .collect(Collectors.toMap(FulfillmentOrderItem::getOrderItemId, Function.identity()));
        Map<Long, Long> allocations = new LinkedHashMap<>();
        command.items().stream()
                .sorted(Comparator.comparingLong(ShipmentCreateCommand.Item::orderItemId))
                .forEach(line -> {
                    if (line.quantity() <= 0 || allocations.containsKey(line.orderItemId())) {
                        throw new FulfillBusinessException(FulfillErrorCode.SHIPMENT_ITEM_INVALID,
                                Map.of("orderItemId", String.valueOf(line.orderItemId())));
                    }
                    FulfillmentOrderItem item = byOrderItemId.get(line.orderItemId());
                    if (item == null) {
                        throw new FulfillBusinessException(FulfillErrorCode.SHIPMENT_ITEM_INVALID,
                                Map.of("orderItemId", String.valueOf(line.orderItemId())));
                    }
                    if (line.quantity() > item.pendingQuantity()) {
                        throw new FulfillBusinessException(FulfillErrorCode.SHIPMENT_QUANTITY_EXCEEDED,
                                Map.of("orderItemId", String.valueOf(line.orderItemId()),
                                        "requested", String.valueOf(line.quantity()),
                                        "pending", String.valueOf(item.pendingQuantity())));
                    }
                    allocations.put(line.orderItemId(), line.quantity());
                });
        return allocations;
    }

    // ------------------------------------------------------------------
    // 包裹构造与进度推进
    // ------------------------------------------------------------------

    private Shipment buildShipment(FulfillmentOrder order, ShipmentCreateCommand command,
                                   Map<Long, Long> allocations) {
        boolean hasCarrier = !isBlank(command.carrierCode());
        boolean hasTracking = !isBlank(command.trackingNo());
        if (hasCarrier != hasTracking) {
            throw new FulfillBusinessException(FulfillErrorCode.SHIPMENT_CARRIER_FIELDS_INVALID,
                    Map.of("fulfillmentNo", order.getFulfillmentNo()));
        }
        if (hasTracking && shipmentRepository.existsByCarrierTracking(order.getTenantId(),
                command.carrierCode(), command.trackingNo())) {
            throw new FulfillBusinessException(FulfillErrorCode.SHIPMENT_TRACKING_DUPLICATED,
                    Map.of("carrierCode", command.carrierCode(), "trackingNo", command.trackingNo()));
        }
        long shipmentId = IdWorker.getId();
        boolean shipped = hasTracking;
        LocalDateTime now = LocalDateTime.now();
        List<ShipmentItem> items = new ArrayList<>(allocations.size());
        for (Map.Entry<Long, Long> entry : allocations.entrySet()) {
            FulfillmentOrderItem fulfillmentItem = order.getItems().stream()
                    .filter(item -> item.getOrderItemId().equals(entry.getKey()))
                    .findFirst()
                    .orElseThrow(() -> new FulfillBusinessException(FulfillErrorCode.SHIPMENT_ITEM_INVALID,
                            Map.of("orderItemId", String.valueOf(entry.getKey()))));
            items.add(ShipmentItem.create(IdWorker.getId(), order.getTenantId(), order.getShopId(),
                    order.getId(), shipmentId, fulfillmentItem.getId(), order.getOrderId(),
                    fulfillmentItem.getOrderItemId(), fulfillmentItem.getSkuId(),
                    fulfillmentItem.getSkuName(), fulfillmentItem.getSkuSpecJson(), entry.getValue()));
        }
        return Shipment.create(shipmentId, order.getTenantId(), order.getShopId(), order.getId(),
                SHIPMENT_NO_PREFIX + shipmentId,
                shipped ? ShipmentStatus.SHIPPED : ShipmentStatus.PENDING_SHIP,
                command.carrierCode(), command.carrierName(), command.trackingNo(),
                command.senderName(), command.senderPhone(), command.senderAddress(),
                order.getReceiver(), shipped ? now : null, command.remark(), items);
    }

    /**
     * 推进履约进度：已发数量累加，并按「是否存在待发货包裹」决定 20 / 30 / 40。
     */
    private void applyProgress(FulfillmentOrder order, Map<Long, Long> allocations) {
        long total = allocations.values().stream().mapToLong(Long::longValue).sum();
        for (FulfillmentOrderItem item : order.getItems()) {
            long quantity = allocations.getOrDefault(item.getOrderItemId(), 0L);
            if (quantity > 0) {
                item.setShippedQuantity(item.getShippedQuantity() + quantity);
            }
        }
        order.setShippedQuantity(order.getShippedQuantity() + total);
        if (shipmentRepository.existsPending(order.getTenantId(), order.getShopId(), order.getId())) {
            order.setStatus(FulfillmentStatus.PROCESSING);
        } else if (order.pendingQuantity() == 0) {
            order.setStatus(FulfillmentStatus.SHIPPED);
            order.setAllShippedAt(LocalDateTime.now());
        } else {
            order.setStatus(FulfillmentStatus.PARTIALLY_SHIPPED);
        }
        fulfillmentOrderRepository.updateProgress(order);
    }

    // ------------------------------------------------------------------
    // 幂等重放
    // ------------------------------------------------------------------

    private Shipment replay(ShipmentOperation operation, String requestHash,
                            ShipmentCreateCommand command, FulfillmentOrder order) {
        if (operation.getRequestHash() == null || !operation.getRequestHash().equals(requestHash)) {
            throw new FulfillBusinessException(FulfillErrorCode.SHIPMENT_IDEMPOTENCY_CONFLICT,
                    Map.of("idempotencyKey", command.idempotencyKey()));
        }
        if (operation.getStatus() != ShipmentOperationStatus.SUCCESS || operation.getShipmentId() == null) {
            throw new FulfillBusinessException(FulfillErrorCode.SHIPMENT_OPERATION_IN_PROGRESS,
                    Map.of("idempotencyKey", command.idempotencyKey()));
        }
        Shipment shipment = shipmentRepository.findById(order.getTenantId(), order.getShopId(),
                        operation.getShipmentId())
                .orElseThrow(() -> new FulfillBusinessException(FulfillErrorCode.SHIPMENT_NOT_FOUND,
                        Map.of("shipmentId", String.valueOf(operation.getShipmentId()))));
        log.info("[FULFILL] 发货请求幂等重放 fulfillmentNo={} shipmentNo={}",
                order.getFulfillmentNo(), shipment.getShipmentNo());
        return shipment;
    }

    /**
     * 请求规范化哈希：字段固定顺序 + 明细按 orderItemId 升序，保证同参同 hash。
     */
    private String requestHash(ShipmentCreateCommand command) {
        StringBuilder builder = new StringBuilder()
                .append(nullSafe(command.carrierCode())).append('|')
                .append(nullSafe(command.carrierName())).append('|')
                .append(nullSafe(command.trackingNo())).append('|')
                .append(nullSafe(command.senderName())).append('|')
                .append(nullSafe(command.senderPhone())).append('|')
                .append(nullSafe(command.senderAddress())).append('|')
                .append(nullSafe(command.remark())).append('|');
        command.items().stream()
                .sorted(Comparator.comparingLong(ShipmentCreateCommand.Item::orderItemId))
                .forEach(item -> builder.append(item.orderItemId()).append(':')
                        .append(item.quantity()).append(';'));
        return Digests.sha256Hex(builder.toString());
    }

    private String nullSafe(String value) {
        return value == null ? "" : value;
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    // ------------------------------------------------------------------
    // Outbox
    // ------------------------------------------------------------------

    /**
     * 已发货包裹投递 FULFILLMENT_SHIPPED（交易服务推进履约进度）；
     * 待发货包裹投递 SHIPMENT_CREATED（V1 无消费方，留给物流对接/通知）。
     */
    private void appendOutbox(FulfillmentOrder order, Shipment shipment) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("tenantId", order.getTenantId());
        payload.put("shopId", order.getShopId());
        payload.put("fulfillmentOrderId", order.getId());
        payload.put("fulfillmentNo", order.getFulfillmentNo());
        payload.put("orderId", order.getOrderId());
        payload.put("orderNo", order.getOrderNo());
        payload.put("shipmentNo", shipment.getShipmentNo());
        payload.put("shipmentStatus", shipment.getStatus().code());
        payload.put("carrierCode", shipment.getCarrierCode());
        payload.put("trackingNo", shipment.getTrackingNo());
        payload.put("shippedQuantity", shipment.totalQuantity());
        payload.put("fulfillmentStatus", order.getStatus().code());
        payload.put("partial", order.pendingQuantity() > 0);
        payload.put("shippedAtMillis", shipment.getShippedAt() == null ? null
                : shipment.getShippedAt().atZone(ZoneId.systemDefault()).toInstant().toEpochMilli());
        String json = toJson(payload);
        if (shipment.getStatus() == ShipmentStatus.SHIPPED) {
            outboxRepository.save(OutboxMessage.fulfillmentShipped(
                    OutboxMessage.fulfillmentShippedEventId(order.getFulfillmentNo(), shipment.getShipmentNo()),
                    order.getTenantId(), order.getShopId(), order.getId(), order.getFulfillmentNo(), json));
        } else {
            outboxRepository.save(OutboxMessage.shipmentCreated(
                    OutboxMessage.shipmentCreatedEventId(shipment.getShipmentNo()),
                    order.getTenantId(), order.getShopId(), shipment.getId(), shipment.getShipmentNo(), json));
        }
    }

    private Map<String, Object> snapshot(Shipment shipment, FulfillmentOrder order) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("fulfillmentNo", order.getFulfillmentNo());
        data.put("shipmentNo", shipment.getShipmentNo());
        data.put("status", shipment.getStatus().code());
        data.put("totalQuantity", shipment.totalQuantity());
        return data;
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new FulfillBusinessException(FulfillErrorCode.SHIPMENT_ITEM_INVALID,
                    Map.of("rule", "snapshot serialize failed"));
        }
    }
}
