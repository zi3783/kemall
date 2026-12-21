package com.kemall.fulfill.fulfillment.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.common.contract.util.Digests;
import com.kemall.fulfill.fulfillment.application.dto.ShipmentDispatchCommand;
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
import com.kemall.fulfill.fulfillment.domain.repository.FulfillmentOrderRepository;
import com.kemall.fulfill.fulfillment.domain.repository.ShipmentOperationRepository;
import com.kemall.fulfill.fulfillment.domain.repository.ShipmentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 确认发货应用服务（20 待发货 → 30 已发货）。
 *
 * <p>固定加锁顺序：履约单 → 包裹 → 明细（按主键升序更新）。确认发货是本系统唯一
 * 累加 shipped_quantity 的入口：建包裹只占用数量，确认交给物流后才计为已发。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ShipmentDispatchAppService {

    /** 幂等记录类型：确认发货 */
    private static final ShipmentOperationType OPERATION_TYPE = ShipmentOperationType.CONFIRM_DISPATCH;

    private final FulfillmentOrderRepository fulfillmentOrderRepository;

    private final ShipmentRepository shipmentRepository;

    private final ShipmentOperationRepository shipmentOperationRepository;

    private final FulfillmentEventPublisher eventPublisher;

    private final ObjectMapper objectMapper;

    /**
     * 确认发货（幂等：同 key 同参重放返回既有包裹，同 key 异参直接拒绝）。
     */
    @Transactional(rollbackFor = Exception.class)
    public Shipment dispatch(ShipmentDispatchCommand command) {
        FulfillmentOrder order = fulfillmentOrderRepository.findByFulfillmentNoForUpdate(
                        command.tenantId(), command.shopId(), command.fulfillmentNo())
                .orElseThrow(() -> new FulfillBusinessException(FulfillErrorCode.FULFILLMENT_NOT_FOUND,
                        Map.of("fulfillmentNo", command.fulfillmentNo())));
        Shipment shipment = shipmentRepository.findByShipmentNoForUpdate(
                        command.tenantId(), command.shopId(), command.shipmentNo())
                .orElseThrow(() -> new FulfillBusinessException(FulfillErrorCode.SHIPMENT_NOT_FOUND,
                        Map.of("shipmentNo", command.shipmentNo())));
        requireBelongsTo(shipment, order);

        String requestHash = requestHash(command);
        var existing = shipmentOperationRepository.findByKey(command.tenantId(), OPERATION_TYPE.code(),
                command.idempotencyKey());
        if (existing.isPresent()) {
            return replay(existing.get(), requestHash, command);
        }

        validate(order, shipment, command);

        ShipmentOperation operation = ShipmentOperation.start(IdWorker.getId(), command.tenantId(),
                command.shopId(), OPERATION_TYPE, command.idempotencyKey(), requestHash, order.getId());
        try {
            shipmentOperationRepository.save(operation);
        } catch (DuplicateKeyException e) {
            // 并发使用了同一个幂等键：另一请求已开始处理
            throw new FulfillBusinessException(FulfillErrorCode.SHIPMENT_OPERATION_IN_PROGRESS,
                    Map.of("idempotencyKey", command.idempotencyKey()));
        }

        shipment.markDispatched(command.carrierCode().trim(), command.carrierName(),
                command.trackingNo().trim(), LocalDateTime.now());
        shipmentRepository.update(shipment);
        applyProgress(order, shipment);

        operation.markSuccess(shipment.getId(), toJson(snapshot(order, shipment)));
        shipmentOperationRepository.update(operation);
        eventPublisher.fulfillmentShipped(order, shipment);
        log.info("[FULFILL] 确认发货完成 fulfillmentNo={} shipmentNo={} quantity={} fulfillmentStatus={}",
                order.getFulfillmentNo(), shipment.getShipmentNo(),
                shipment.totalQuantity(), order.getStatus().code());
        return shipment;
    }

    // ------------------------------------------------------------------
    // 校验
    // ------------------------------------------------------------------

    private void requireBelongsTo(Shipment shipment, FulfillmentOrder order) {
        if (!order.getId().equals(shipment.getFulfillmentOrderId())) {
            throw new FulfillBusinessException(FulfillErrorCode.SHIPMENT_NOT_FOUND,
                    Map.of("shipmentNo", shipment.getShipmentNo(),
                            "fulfillmentNo", order.getFulfillmentNo()));
        }
    }

    /**
     * 履约单状态、包裹状态、运单号唯一性校验。
     */
    private void validate(FulfillmentOrder order, Shipment shipment, ShipmentDispatchCommand command) {
        FulfillmentStatus status = order.getStatus();
        if (status != FulfillmentStatus.PENDING && status != FulfillmentStatus.PROCESSING
                && status != FulfillmentStatus.PARTIALLY_SHIPPED) {
            throw new FulfillBusinessException(FulfillErrorCode.FULFILLMENT_STATUS_INVALID,
                    Map.of("fulfillmentNo", order.getFulfillmentNo(),
                            "status", String.valueOf(status == null ? null : status.code())));
        }
        if (!shipment.isPendingShip()) {
            throw new FulfillBusinessException(FulfillErrorCode.SHIPMENT_STATUS_INVALID,
                    Map.of("shipmentNo", shipment.getShipmentNo(),
                            "status", String.valueOf(shipment.getStatus() == null
                                    ? null : shipment.getStatus().code())));
        }
        if (isBlank(command.carrierCode()) || isBlank(command.trackingNo())) {
            throw new FulfillBusinessException(FulfillErrorCode.SHIPMENT_CARRIER_FIELDS_INVALID,
                    Map.of("shipmentNo", shipment.getShipmentNo()));
        }
        if (shipmentRepository.existsByCarrierTracking(order.getTenantId(),
                command.carrierCode().trim(), command.trackingNo().trim())) {
            throw new FulfillBusinessException(FulfillErrorCode.SHIPMENT_TRACKING_DUPLICATED,
                    Map.of("carrierCode", command.carrierCode(), "trackingNo", command.trackingNo()));
        }
    }

    // ------------------------------------------------------------------
    // 进度推进
    // ------------------------------------------------------------------

    /**
     * 累加已发数量：明细按主键升序，履约单按剩余待发判断 30 部分发货 / 40 全部发货。
     */
    private void applyProgress(FulfillmentOrder order, Shipment shipment) {
        Map<Long, FulfillmentOrderItem> byItemId = order.getItems().stream()
                .collect(Collectors.toMap(FulfillmentOrderItem::getId, Function.identity()));
        for (ShipmentItem shipmentItem : shipment.getItems()) {
            FulfillmentOrderItem item = byItemId.get(shipmentItem.getFulfillmentOrderItemId());
            if (item != null) {
                item.setShippedQuantity(item.getShippedQuantity() + shipmentItem.getQuantity());
            }
        }
        order.setShippedQuantity(order.getShippedQuantity() + shipment.totalQuantity());
        if (order.pendingQuantity() == 0) {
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
                            ShipmentDispatchCommand command) {
        if (operation.getRequestHash() == null || !operation.getRequestHash().equals(requestHash)) {
            throw new FulfillBusinessException(FulfillErrorCode.SHIPMENT_IDEMPOTENCY_CONFLICT,
                    Map.of("idempotencyKey", command.idempotencyKey()));
        }
        if (operation.getStatus() != ShipmentOperationStatus.SUCCESS) {
            throw new FulfillBusinessException(FulfillErrorCode.SHIPMENT_OPERATION_IN_PROGRESS,
                    Map.of("idempotencyKey", command.idempotencyKey()));
        }
        Shipment shipment = shipmentRepository.findByShipmentNo(command.tenantId(), command.shopId(),
                        command.shipmentNo())
                .orElseThrow(() -> new FulfillBusinessException(FulfillErrorCode.SHIPMENT_NOT_FOUND,
                        Map.of("shipmentNo", command.shipmentNo())));
        log.info("[FULFILL] 确认发货请求幂等重放 shipmentNo={}", shipment.getShipmentNo());
        return shipment;
    }

    /**
     * 请求规范化哈希：字段固定顺序，保证同参同 hash。
     */
    private String requestHash(ShipmentDispatchCommand command) {
        String raw = nullSafe(command.carrierCode()) + '|' + nullSafe(command.carrierName()) + '|'
                + nullSafe(command.trackingNo());
        return Digests.sha256Hex(raw);
    }

    private Map<String, Object> snapshot(FulfillmentOrder order, Shipment shipment) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("fulfillmentNo", order.getFulfillmentNo());
        data.put("shipmentNo", shipment.getShipmentNo());
        data.put("status", shipment.getStatus().code());
        data.put("carrierCode", shipment.getCarrierCode());
        data.put("trackingNo", shipment.getTrackingNo());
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

    private String nullSafe(String value) {
        return value == null ? "" : value;
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
