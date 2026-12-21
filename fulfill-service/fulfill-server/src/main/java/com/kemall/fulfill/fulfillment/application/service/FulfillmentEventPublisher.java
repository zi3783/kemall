package com.kemall.fulfill.fulfillment.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.fulfill.fulfillment.domain.exception.FulfillBusinessException;
import com.kemall.fulfill.fulfillment.domain.exception.FulfillErrorCode;
import com.kemall.fulfill.fulfillment.domain.model.FulfillmentOrder;
import com.kemall.fulfill.fulfillment.domain.model.Shipment;
import com.kemall.fulfill.outbox.application.service.OutboxImmediateTrigger;
import com.kemall.fulfill.outbox.domain.model.OutboxMessage;
import com.kemall.fulfill.outbox.domain.repository.OutboxRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 履约领域事件发布器（事务内写 Outbox，提交后立即触发投递）。
 *
 * <p>聚合维度：履约进度类事件挂在 FULFILLMENT_ORDER，包裹创建事件挂在 SHIPMENT；
 * 事件 ID 按业务编号派生，唯一键兜底防重复写入。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FulfillmentEventPublisher {

    private final OutboxRepository outboxRepository;

    private final OutboxImmediateTrigger outboxImmediateTrigger;

    private final ObjectMapper objectMapper;

    /**
     * 包裹已创建（20 待发货，尚无运单号）。
     */
    public void shipmentCreated(FulfillmentOrder order, Shipment shipment) {
        outboxRepository.save(OutboxMessage.shipmentCreated(
                OutboxMessage.shipmentCreatedEventId(shipment.getShipmentNo()),
                order.getTenantId(), order.getShopId(), shipment.getId(), shipment.getShipmentNo(),
                toJson(payload(order, shipment))));
        outboxImmediateTrigger.trigger();
        log.info("[FULFILL][OUTBOX] 待发货包裹事件已写入 fulfillmentNo={} shipmentNo={}",
                order.getFulfillmentNo(), shipment.getShipmentNo());
    }

    /**
     * 履约单已发货（包裹 30 已发货，交易服务据此推进履约进度）。
     */
    public void fulfillmentShipped(FulfillmentOrder order, Shipment shipment) {
        outboxRepository.save(OutboxMessage.fulfillmentShipped(
                OutboxMessage.fulfillmentShippedEventId(order.getFulfillmentNo(), shipment.getShipmentNo()),
                order.getTenantId(), order.getShopId(), order.getId(), order.getFulfillmentNo(),
                toJson(payload(order, shipment))));
        outboxImmediateTrigger.trigger();
        log.info("[FULFILL][OUTBOX] 履约发货事件已写入 fulfillmentNo={} shipmentNo={} partial={}",
                order.getFulfillmentNo(), shipment.getShipmentNo(), order.pendingQuantity() > 0);
    }

    /**
     * 履约单已完成（全部应履约数量已签收），交易服务消费后置 50 已完成。
     */
    public void fulfillmentCompleted(FulfillmentOrder order) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("tenantId", order.getTenantId());
        payload.put("shopId", order.getShopId());
        payload.put("fulfillmentOrderId", order.getId());
        payload.put("fulfillmentNo", order.getFulfillmentNo());
        payload.put("orderId", order.getOrderId());
        payload.put("orderNo", order.getOrderNo());
        payload.put("totalQuantity", order.getTotalQuantity());
        payload.put("receivedQuantity", order.getReceivedQuantity());
        payload.put("fulfillmentStatus", order.getStatus().code());
        payload.put("completedAtMillis", toMillis(order.getCompletedAt()));
        outboxRepository.save(OutboxMessage.fulfillmentCompleted(
                OutboxMessage.fulfillmentCompletedEventId(order.getFulfillmentNo()),
                order.getTenantId(), order.getShopId(), order.getId(), order.getFulfillmentNo(),
                toJson(payload)));
        outboxImmediateTrigger.trigger();
        log.info("[FULFILL][OUTBOX] 履约完成事件已写入 fulfillmentNo={} receivedQuantity={}",
                order.getFulfillmentNo(), order.getReceivedQuantity());
    }

    private Map<String, Object> payload(FulfillmentOrder order, Shipment shipment) {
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
        payload.put("carrierName", shipment.getCarrierName());
        payload.put("trackingNo", shipment.getTrackingNo());
        payload.put("shippedQuantity", shipment.totalQuantity());
        payload.put("fulfillmentStatus", order.getStatus().code());
        payload.put("partial", order.pendingQuantity() > 0);
        payload.put("shippedAtMillis", toMillis(shipment.getShippedAt()));
        return payload;
    }

    private Long toMillis(LocalDateTime time) {
        return time == null ? null : time.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new FulfillBusinessException(FulfillErrorCode.FULFILLMENT_PAYLOAD_INVALID,
                    Map.of("rule", "event serialize failed"));
        }
    }
}
