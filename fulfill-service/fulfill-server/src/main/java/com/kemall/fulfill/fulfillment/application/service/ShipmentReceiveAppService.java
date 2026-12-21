package com.kemall.fulfill.fulfillment.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.common.contract.util.Digests;
import com.kemall.fulfill.fulfillment.application.dto.ShipmentReceiveCommand;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 确认签收应用服务：物流回调、店铺手工签收、C 端确认收货三个入口共用同一套签收逻辑。
 *
 * <p>固定加锁顺序：履约单 → 包裹 → 明细（按主键升序）。签收数量一次性回写
 * received_quantity；当 received + cancelled 达到应履约总量时履约单置 60 已完成并投递
 * FULFILLMENT_COMPLETED（交易服务消费后置 50 已完成），否则置 50 部分签收。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ShipmentReceiveAppService {

    /** 幂等记录类型：确认签收 */
    private static final ShipmentOperationType OPERATION_TYPE = ShipmentOperationType.CONFIRM_RECEIVE;

    /** 签收来源：物流回调 */
    private static final int SOURCE_CALLBACK = 1;

    /** 签收来源：店铺 */
    private static final int SOURCE_SHOP = 2;

    /** 签收来源：消费者 */
    private static final int SOURCE_CONSUMER = 3;

    private final FulfillmentOrderRepository fulfillmentOrderRepository;

    private final ShipmentRepository shipmentRepository;

    private final ShipmentOperationRepository shipmentOperationRepository;

    private final FulfillmentEventPublisher eventPublisher;

    private final ObjectMapper objectMapper;

    /**
     * 店铺手工签收（幂等：同 key 同参重放直接返回该包裹）。
     */
    @Transactional(rollbackFor = Exception.class)
    public Shipment receiveByShop(ShipmentReceiveCommand command) {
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

        ShipmentOperation operation = ShipmentOperation.start(IdWorker.getId(), command.tenantId(),
                command.shopId(), OPERATION_TYPE, command.idempotencyKey(), requestHash, order.getId());
        try {
            shipmentOperationRepository.save(operation);
        } catch (DuplicateKeyException e) {
            throw new FulfillBusinessException(FulfillErrorCode.SHIPMENT_OPERATION_IN_PROGRESS,
                    Map.of("idempotencyKey", command.idempotencyKey()));
        }

        // 已签收的包裹直接幂等成功：签收是终态，重复请求不应报错
        if (shipment.getStatus() != ShipmentStatus.RECEIVED) {
            requireOrderReceivable(order);
            if (!isReceivable(shipment.getStatus())) {
                throw new FulfillBusinessException(FulfillErrorCode.RECEIVE_STATUS_INVALID,
                        Map.of("shipmentNo", shipment.getShipmentNo(),
                                "status", String.valueOf(shipment.getStatus() == null
                                        ? null : shipment.getStatus().code())));
            }
            signShipment(order, shipment, SOURCE_SHOP, command.signedBy());
            updateOrderAfterReceive(order);
        }
        operation.markSuccess(shipment.getId(), toJson(snapshot(order, shipment)));
        shipmentOperationRepository.update(operation);
        log.info("[FULFILL] 店铺签收完成 fulfillmentNo={} shipmentNo={} fulfillmentStatus={}",
                order.getFulfillmentNo(), shipment.getShipmentNo(), order.getStatus().code());
        return shipment;
    }

    /**
     * C 端确认收货：一键签收该订单下所有在途包裹（校验订单归属）。
     */
    @Transactional(rollbackFor = Exception.class)
    public void receiveByConsumer(long tenantId, long userId, String orderNo) {
        FulfillmentOrder found = fulfillmentOrderRepository.findByOrderNo(tenantId, orderNo)
                .orElseThrow(() -> new FulfillBusinessException(FulfillErrorCode.FULFILLMENT_NOT_FOUND,
                        Map.of("orderNo", orderNo)));
        requireOwnership(found, userId);
        FulfillmentOrder order = fulfillmentOrderRepository.findByFulfillmentNoForUpdate(tenantId,
                        found.getShopId(), found.getFulfillmentNo())
                .orElseThrow(() -> new FulfillBusinessException(FulfillErrorCode.FULFILLMENT_NOT_FOUND,
                        Map.of("orderNo", orderNo)));
        if (order.getStatus() == FulfillmentStatus.COMPLETED) {
            // 已完成订单重复确认收货：幂等返回
            return;
        }
        requireOrderReceivable(order);
        List<Shipment> shipments = shipmentRepository.findByFulfillmentOrderId(tenantId,
                order.getShopId(), order.getId());
        int signed = 0;
        for (Shipment candidate : shipments) {
            if (candidate.getStatus() == ShipmentStatus.RECEIVED) {
                continue;
            }
            Shipment shipment = shipmentRepository.findByShipmentNoForUpdate(tenantId,
                            order.getShopId(), candidate.getShipmentNo())
                    .orElseThrow(() -> new FulfillBusinessException(FulfillErrorCode.SHIPMENT_NOT_FOUND,
                            Map.of("shipmentNo", candidate.getShipmentNo())));
            // 加锁后以最新状态判断：并发回调签收或待发货包裹会在这里被跳过
            if (signShipment(order, shipment, SOURCE_CONSUMER, userId)) {
                signed++;
            }
        }
        if (signed == 0) {
            throw new FulfillBusinessException(FulfillErrorCode.RECEIVE_STATUS_INVALID,
                    Map.of("orderNo", orderNo, "reason", "no receivable shipment"));
        }
        updateOrderAfterReceive(order);
        log.info("[FULFILL] 消费者确认收货完成 orderNo={} shipments={} fulfillmentStatus={}",
                orderNo, signed, order.getStatus().code());
    }

    /**
     * 物流回调签收（source = 1）：由物流轨迹回调在验签、落轨迹的同一事务内调用。
     */
    @Transactional(rollbackFor = Exception.class)
    public void receiveFromCallback(long tenantId, long shopId, long shipmentId) {
        Shipment located = shipmentRepository.findById(tenantId, shopId, shipmentId)
                .orElseThrow(() -> new FulfillBusinessException(FulfillErrorCode.SHIPMENT_NOT_FOUND,
                        Map.of("shipmentId", String.valueOf(shipmentId))));
        FulfillmentOrder order = fulfillmentOrderRepository.findByIdForUpdate(tenantId, shopId,
                        located.getFulfillmentOrderId())
                .orElseThrow(() -> new FulfillBusinessException(FulfillErrorCode.FULFILLMENT_NOT_FOUND,
                        Map.of("fulfillmentOrderId", String.valueOf(located.getFulfillmentOrderId()))));
        Shipment shipment = shipmentRepository.findByShipmentNoForUpdate(tenantId, shopId,
                        located.getShipmentNo())
                .orElseThrow(() -> new FulfillBusinessException(FulfillErrorCode.SHIPMENT_NOT_FOUND,
                        Map.of("shipmentNo", located.getShipmentNo())));
        if (shipment.getStatus() == ShipmentStatus.RECEIVED) {
            return;
        }
        requireOrderReceivable(order);
        if (!signShipment(order, shipment, SOURCE_CALLBACK, null)) {
            // 非可签收状态（如已取消包裹）只保留轨迹，不改履约进度
            return;
        }
        updateOrderAfterReceive(order);
        log.info("[FULFILL] 物流回调签收完成 fulfillmentNo={} shipmentNo={} fulfillmentStatus={}",
                order.getFulfillmentNo(), shipment.getShipmentNo(), order.getStatus().code());
    }

    // ------------------------------------------------------------------
    // 签收与进度推进
    // ------------------------------------------------------------------

    /**
     * 单个包裹签收：包裹 60 + signed_*，并累加履约单/明细的已签收数量（履约单由调用方统一落库）。
     *
     * @return true 表示本次完成签收；包裹已签收或当前状态不可签收时返回 false
     */
    private boolean signShipment(FulfillmentOrder order, Shipment shipment, int source, Long signedBy) {
        if (shipment.getStatus() == ShipmentStatus.RECEIVED || !isReceivable(shipment.getStatus())) {
            return false;
        }
        shipment.markReceived(source, signedBy, LocalDateTime.now());
        shipmentRepository.update(shipment);

        Map<Long, FulfillmentOrderItem> byItemId = order.getItems().stream()
                .collect(Collectors.toMap(FulfillmentOrderItem::getId, Function.identity()));
        for (ShipmentItem shipmentItem : shipment.getItems()) {
            FulfillmentOrderItem item = byItemId.get(shipmentItem.getFulfillmentOrderItemId());
            if (item != null) {
                item.setReceivedQuantity(item.getReceivedQuantity() + shipmentItem.getQuantity());
            }
        }
        order.setReceivedQuantity(order.getReceivedQuantity() + shipment.totalQuantity());
        return true;
    }

    /**
     * 履约单签收进度落库：全部签收 → 60 已完成并投递完成事件；否则 50 部分签收。
     */
    private void updateOrderAfterReceive(FulfillmentOrder order) {
        boolean completed = order.getReceivedQuantity() + order.getCancelledQuantity()
                >= order.getTotalQuantity();
        if (completed) {
            order.setStatus(FulfillmentStatus.COMPLETED);
            order.setCompletedAt(LocalDateTime.now());
        } else {
            order.setStatus(FulfillmentStatus.PARTIALLY_RECEIVED);
        }
        fulfillmentOrderRepository.updateProgress(order);
        if (completed) {
            eventPublisher.fulfillmentCompleted(order);
        }
    }

    private void requireOrderReceivable(FulfillmentOrder order) {
        FulfillmentStatus status = order.getStatus();
        if (status != FulfillmentStatus.PROCESSING && status != FulfillmentStatus.PARTIALLY_SHIPPED
                && status != FulfillmentStatus.SHIPPED && status != FulfillmentStatus.PARTIALLY_RECEIVED) {
            throw new FulfillBusinessException(FulfillErrorCode.RECEIVE_STATUS_INVALID,
                    Map.of("fulfillmentNo", order.getFulfillmentNo(),
                            "status", String.valueOf(status == null ? null : status.code())));
        }
    }

    /**
     * 可签收的包裹状态：30 已发货 / 40 运输中 / 50 派送中 / 70 异常（异常件也可能被签收）。
     */
    private boolean isReceivable(ShipmentStatus status) {
        return status == ShipmentStatus.SHIPPED || status == ShipmentStatus.IN_TRANSIT
                || status == ShipmentStatus.DELIVERING || status == ShipmentStatus.EXCEPTION;
    }

    private void requireBelongsTo(Shipment shipment, FulfillmentOrder order) {
        if (!order.getId().equals(shipment.getFulfillmentOrderId())) {
            throw new FulfillBusinessException(FulfillErrorCode.SHIPMENT_NOT_FOUND,
                    Map.of("shipmentNo", shipment.getShipmentNo(),
                            "fulfillmentNo", order.getFulfillmentNo()));
        }
    }

    private void requireOwnership(FulfillmentOrder order, long userId) {
        if (!Long.valueOf(userId).equals(order.getUserId())) {
            throw new FulfillBusinessException(FulfillErrorCode.FULFILLMENT_OWNERSHIP_INVALID,
                    Map.of("fulfillmentNo", order.getFulfillmentNo()));
        }
    }

    // ------------------------------------------------------------------
    // 幂等重放
    // ------------------------------------------------------------------

    private Shipment replay(ShipmentOperation operation, String requestHash,
                            ShipmentReceiveCommand command) {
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
        log.info("[FULFILL] 店铺签收请求幂等重放 shipmentNo={}", shipment.getShipmentNo());
        return shipment;
    }

    private String requestHash(ShipmentReceiveCommand command) {
        return Digests.sha256Hex(command.fulfillmentNo() + '|' + command.shipmentNo());
    }

    private Map<String, Object> snapshot(FulfillmentOrder order, Shipment shipment) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("fulfillmentNo", order.getFulfillmentNo());
        data.put("shipmentNo", shipment.getShipmentNo());
        data.put("shipmentStatus", shipment.getStatus().code());
        data.put("fulfillmentStatus", order.getStatus().code());
        data.put("receivedQuantity", order.getReceivedQuantity());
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
