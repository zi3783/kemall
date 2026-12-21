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
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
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
 * <p>事务内顺序：锁履约单 → 幂等键裁决 → 校验明细与可分配数量 → 写操作记录 → 写包裹与包裹明细
 * → 更新履约进度与状态 → 写 Outbox 事件。未带运单号的包裹处于 20 待发货，只占用数量
 * （reserved），不累加 shipped_quantity；带运单号建单等同于建单即确认发货，立即累加已发数量。</p>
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

    private final FulfillmentEventPublisher eventPublisher;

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
        attachReserved(order);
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

        applyProgress(order, allocations, shipment);
        operation.markSuccess(shipment.getId(), toJson(snapshot(shipment, order)));
        shipmentOperationRepository.update(operation);
        if (shipment.getStatus() == ShipmentStatus.SHIPPED) {
            eventPublisher.fulfillmentShipped(order, shipment);
        } else {
            eventPublisher.shipmentCreated(order, shipment);
        }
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
     * 装配 20 待发货包裹已占用数量：可分配数量 = 待发 - reserved，避免同一数量被重复分配。
     */
    private void attachReserved(FulfillmentOrder order) {
        Map<Long, Long> reserved = shipmentRepository.reservedQuantities(
                order.getTenantId(), order.getShopId(), order.getId());
        for (FulfillmentOrderItem item : order.getItems()) {
            item.setReservedQuantity(reserved.getOrDefault(item.getId(), 0L));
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
                    if (line.quantity() > item.availableQuantity()) {
                        throw new FulfillBusinessException(FulfillErrorCode.SHIPMENT_QUANTITY_EXCEEDED,
                                Map.of("orderItemId", String.valueOf(line.orderItemId()),
                                        "requested", String.valueOf(line.quantity()),
                                        "available", String.valueOf(item.availableQuantity())));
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
     * 推进履约状态：包裹为 30 已发货时才累加已发数量（确认发货口径）；
     * 存在 20 待发货包裹 → 20 处理中；否则待发为 0 → 40 全部发货，其余 → 30 部分发货。
     */
    private void applyProgress(FulfillmentOrder order, Map<Long, Long> allocations, Shipment shipment) {
        boolean shipped = shipment.getStatus() == ShipmentStatus.SHIPPED;
        if (shipped) {
            long total = allocations.values().stream().mapToLong(Long::longValue).sum();
            for (FulfillmentOrderItem item : order.getItems()) {
                long quantity = allocations.getOrDefault(item.getOrderItemId(), 0L);
                if (quantity > 0) {
                    item.setShippedQuantity(item.getShippedQuantity() + quantity);
                }
            }
            order.setShippedQuantity(order.getShippedQuantity() + total);
        }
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
    // 结果快照
    // ------------------------------------------------------------------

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
