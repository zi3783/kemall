package com.kemall.aftersale.aftersale.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.aftersale.aftersale.application.dto.AftersaleDispatchCommand;
import com.kemall.aftersale.aftersale.application.dto.AftersaleReturnCommand;
import com.kemall.aftersale.aftersale.application.support.AftersaleOperationGate;
import com.kemall.aftersale.aftersale.controller.dto.ReturnShipmentResp;
import com.kemall.aftersale.aftersale.domain.exception.AftersaleBusinessException;
import com.kemall.aftersale.aftersale.domain.exception.AftersaleErrorCode;
import com.kemall.aftersale.aftersale.domain.model.AftersaleLog;
import com.kemall.aftersale.aftersale.domain.model.AftersaleOrder;
import com.kemall.aftersale.aftersale.domain.model.AftersaleStatus;
import com.kemall.aftersale.aftersale.domain.repository.AftersaleLogRepository;
import com.kemall.aftersale.aftersale.domain.repository.AftersaleOrderRepository;
import com.kemall.aftersale.operation.domain.model.AftersaleOperation;
import com.kemall.aftersale.operation.domain.model.OperatorType;
import com.kemall.aftersale.outbox.application.service.OutboxImmediateTrigger;
import com.kemall.aftersale.outbox.domain.model.OutboxMessage;
import com.kemall.aftersale.outbox.domain.repository.OutboxRepository;
import com.kemall.aftersale.shipment.domain.model.ReturnShipment;
import com.kemall.aftersale.shipment.domain.model.ReturnShipmentItem;
import com.kemall.aftersale.shipment.domain.model.ReturnShipmentStatus;
import com.kemall.aftersale.shipment.domain.repository.ReturnShipmentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 退货包裹本地事务（消费者端：创建包裹 / 填写物流）。
 *
 * <p>事务内顺序：主单+明细行锁（固定顺序）→ 归属/状态校验 → 跨包裹数量累计校验 →
 * 包裹落库 → 填物流时推进包裹与主单状态 → 日志/Outbox → 幂等成功标记（同一事务）。</p>
 *
 * <p>状态联动：包裹填物流（20 运输中）且主单处于 40 等待退货时推进主单 50 退货运输中；
 * 已在 50 则仅登记包裹事件（每包裹一个 RETURN_SHIPPED 事件，eventId 含 returnNo）。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AftersaleReturnTxService {

    /** 退货包裹单号前缀（RS + 雪花ID） */
    public static final String RETURN_NO_PREFIX = "RS";

    private final AftersaleOrderRepository orderRepository;

    private final AftersaleLogRepository logRepository;

    private final ReturnShipmentRepository shipmentRepository;

    private final OutboxRepository outboxRepository;

    private final OutboxImmediateTrigger outboxImmediateTrigger;

    private final AftersaleOperationGate operationGate;

    private final ObjectMapper objectMapper;

    /**
     * 创建退货包裹（本地事务）：带物流时建单即寄出。
     */
    @Transactional(rollbackFor = Exception.class)
    public ReturnShipmentResp createReturn(AftersaleReturnCommand command, Long operationId) {
        LocalDateTime now = LocalDateTime.now();

        // 主单 + 明细行锁（固定加锁顺序：主单 → 明细 → 包裹）
        AftersaleOrder order = lockOrder(command.tenantId(), command.shopId(), command.aftersaleNo());
        assertConsumerOwns(order, command.userId());
        if (order.getStatus() != AftersaleStatus.WAIT_RETURN) {
            throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_STATUS_INVALID,
                    Map.of("aftersaleNo", command.aftersaleNo(),
                            "status", String.valueOf(order.getStatus().code())));
        }

        Map<Long, Long> returned = shipmentRepository.sumReturnedQtyByAftersale(
                command.tenantId(), command.shopId(), order.getId());
        List<ReturnShipmentItem> items = buildItems(command, order, returned);

        // 建单即寄出：运单号占用校验
        boolean withTracking = command.withTracking();
        if (withTracking && shipmentRepository.existsActiveByCarrierTracking(command.tenantId(),
                command.carrierCode().trim(), command.trackingNo().trim())) {
            throw new AftersaleBusinessException(AftersaleErrorCode.SHIPMENT_TRACKING_DUPLICATED,
                    Map.of("carrierCode", command.carrierCode(),
                            "trackingNo", command.trackingNo()));
        }

        String returnNo = RETURN_NO_PREFIX + IdWorker.getId();
        ReturnShipment shipment = ReturnShipment.create(IdWorker.getId(), command.tenantId(),
                command.shopId(), order.getId(), returnNo, command.senderName(), command.senderPhone(),
                items);
        if (withTracking) {
            shipment.dispatch(command.carrierCode().trim(), command.carrierName(),
                    command.trackingNo().trim(), now);
        }
        shipmentRepository.save(shipment);

        String eventId = null;
        if (withTracking) {
            // 主单 40 等待退货 → 50 退货运输中（首次寄出）
            if (order.getStatus() == AftersaleStatus.WAIT_RETURN) {
                order.transitionTo(AftersaleStatus.RETURN_SHIPPING, now);
                orderRepository.update(order);
                logRepository.save(AftersaleLog.of(IdWorker.getId(), command.tenantId(),
                        command.shopId(), order.getId(), AftersaleStatus.WAIT_RETURN.code(),
                        AftersaleStatus.RETURN_SHIPPING.code(), AftersaleOperation.TYPE_CREATE_RETURN,
                        OperatorType.CONSUMER, command.userId(), "退货包裹 " + returnNo + " 已寄出", now));
            }
            eventId = OutboxMessage.EVENT_ID_PREFIX_RETURN_SHIPPED + order.getAftersaleNo()
                    + ":" + returnNo;
            outboxRepository.save(OutboxMessage.of(OutboxMessage.EVENT_AFTERSALE_RETURN_SHIPPED,
                    eventId, command.tenantId(), command.shopId(), order.getId(),
                    order.getAftersaleNo(), toJson(returnShippedPayload(order, shipment))));
        }

        operationGate.markSuccess(operationId, order.getId(),
                successPayload(shipment, order.getAftersaleNo()));
        outboxImmediateTrigger.trigger();
        log.info("[AFTERSALE] 退货包裹创建 aftersaleNo={} returnNo={} withTracking={} status={}",
                command.aftersaleNo(), returnNo, withTracking, shipment.getStatus().code());
        return toResp(shipment);
    }

    /**
     * 填写退货物流（本地事务）：包裹 10 待寄出 → 20 运输中，主单联动推进。
     */
    @Transactional(rollbackFor = Exception.class)
    public ReturnShipmentResp dispatch(AftersaleDispatchCommand command, Long operationId) {
        LocalDateTime now = LocalDateTime.now();

        // 加锁顺序：主单 → 明细 → 包裹
        AftersaleOrder order = lockOrder(command.tenantId(), command.shopId(), command.aftersaleNo());
        assertConsumerOwns(order, command.userId());
        ReturnShipment shipment = shipmentRepository.findByReturnNo(command.tenantId(), command.returnNo())
                .orElseThrow(() -> new AftersaleBusinessException(AftersaleErrorCode.SHIPMENT_NOT_FOUND,
                        Map.of("returnNo", command.returnNo())));
        shipment = shipmentRepository.findByIdForUpdate(command.tenantId(), command.shopId(),
                shipment.getId()).orElseThrow(() -> new AftersaleBusinessException(
                AftersaleErrorCode.SHIPMENT_NOT_FOUND, Map.of("returnNo", command.returnNo())));
        if (!order.getId().equals(shipment.getAftersaleId())) {
            throw new AftersaleBusinessException(AftersaleErrorCode.SHIPMENT_NOT_FOUND,
                    Map.of("returnNo", command.returnNo(), "aftersaleNo", command.aftersaleNo()));
        }
        if (shipmentRepository.existsActiveByCarrierTracking(command.tenantId(),
                command.carrierCode().trim(), command.trackingNo().trim())) {
            throw new AftersaleBusinessException(AftersaleErrorCode.SHIPMENT_TRACKING_DUPLICATED,
                    Map.of("carrierCode", command.carrierCode(),
                            "trackingNo", command.trackingNo()));
        }

        shipment.dispatch(command.carrierCode().trim(), command.carrierName(),
                command.trackingNo().trim(), now);
        shipmentRepository.update(shipment);

        if (order.getStatus() == AftersaleStatus.WAIT_RETURN) {
            order.transitionTo(AftersaleStatus.RETURN_SHIPPING, now);
            orderRepository.update(order);
            logRepository.save(AftersaleLog.of(IdWorker.getId(), command.tenantId(),
                    command.shopId(), order.getId(), AftersaleStatus.WAIT_RETURN.code(),
                    AftersaleStatus.RETURN_SHIPPING.code(), AftersaleOperation.TYPE_DISPATCH_RETURN,
                    OperatorType.CONSUMER, command.userId(),
                    "退货包裹 " + command.returnNo() + " 已寄出", now));
        }
        outboxRepository.save(OutboxMessage.of(OutboxMessage.EVENT_AFTERSALE_RETURN_SHIPPED,
                OutboxMessage.EVENT_ID_PREFIX_RETURN_SHIPPED + order.getAftersaleNo()
                        + ":" + command.returnNo(),
                command.tenantId(), command.shopId(), order.getId(), order.getAftersaleNo(),
                toJson(returnShippedPayload(order, shipment))));

        operationGate.markSuccess(operationId, order.getId(),
                successPayload(shipment, order.getAftersaleNo()));
        outboxImmediateTrigger.trigger();
        log.info("[AFTERSALE] 退货包裹填物流 aftersaleNo={} returnNo={} carrier={} tracking={}",
                command.aftersaleNo(), command.returnNo(), command.carrierCode(), command.trackingNo());
        return toResp(shipment);
    }

    // ------------------------------------------------------------------
    // 校验与构造
    // ------------------------------------------------------------------

    /**
     * 主单 + 明细行锁（固定加锁顺序入口）。
     */
    private AftersaleOrder lockOrder(long tenantId, long shopId, String aftersaleNo) {
        AftersaleOrder located = orderRepository.findByAftersaleNo(tenantId, aftersaleNo)
                .orElseThrow(() -> new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_NOT_FOUND,
                        Map.of("aftersaleNo", aftersaleNo)));
        return orderRepository.findByIdForUpdate(tenantId, shopId, located.getId())
                .orElseThrow(() -> new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_NOT_FOUND,
                        Map.of("aftersaleNo", aftersaleNo)));
    }

    private void assertConsumerOwns(AftersaleOrder order, long userId) {
        if (!order.getUserId().equals(userId)) {
            throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_OWNERSHIP_INVALID,
                    Map.of("aftersaleNo", order.getAftersaleNo(),
                            "userId", String.valueOf(userId)));
        }
    }

    /**
     * 寄回明细构造：行归属校验 + 跨包裹累计数量 ≤ 审核通过数量（行锁下校验）。
     */
    private List<ReturnShipmentItem> buildItems(AftersaleReturnCommand command, AftersaleOrder order,
                                                Map<Long, Long> returned) {
        List<AftersaleReturnCommand.Item> lines = command.items();
        if (lines == null || lines.isEmpty() || lines.size() > 100) {
            throw new AftersaleBusinessException(AftersaleErrorCode.SHIPMENT_QTY_REQUIRED,
                    Map.of("rule", "items 1..100 required"));
        }
        Map<Long, com.kemall.aftersale.aftersale.domain.model.AftersaleItem> byId = order.itemsById();
        List<ReturnShipmentItem> items = new ArrayList<>(lines.size());
        for (AftersaleReturnCommand.Item line : lines) {
            com.kemall.aftersale.aftersale.domain.model.AftersaleItem aftersaleItem =
                    byId.get(line.aftersaleItemId());
            if (aftersaleItem == null) {
                throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_ITEM_INVALID,
                        Map.of("aftersaleItemId", String.valueOf(line.aftersaleItemId())));
            }
            long already = returned.getOrDefault(line.aftersaleItemId(), 0L);
            long approved = aftersaleItem.getApprovedQty() == null ? 0L : aftersaleItem.getApprovedQty();
            if (already + line.returnQty() > approved) {
                throw new AftersaleBusinessException(AftersaleErrorCode.SHIPMENT_QUANTITY_EXCEEDED,
                        Map.of("aftersaleItemId", String.valueOf(line.aftersaleItemId()),
                                "returned", String.valueOf(already),
                                "requested", String.valueOf(line.returnQty()),
                                "approved", String.valueOf(approved)));
            }
            items.add(ReturnShipmentItem.builder()
                    .id(IdWorker.getId())
                    .tenantId(command.tenantId())
                    .shopId(command.shopId())
                    .aftersaleId(order.getId())
                    .aftersaleItemId(line.aftersaleItemId())
                    .returnQty(line.returnQty())
                    .createdAt(LocalDateTime.now())
                    .build());
        }
        return items;
    }

    // ------------------------------------------------------------------
    // 视图与载荷
    // ------------------------------------------------------------------

    public ReturnShipmentResp toResp(ReturnShipment shipment) {
        List<ReturnShipmentResp.Item> items = shipment.getItems().stream()
                .map(item -> new ReturnShipmentResp.Item(item.getAftersaleItemId(), item.getReturnQty()))
                .toList();
        return new ReturnShipmentResp(shipment.getId(), shipment.getReturnNo(),
                shipment.getCarrierCode(), shipment.getCarrierName(), shipment.getTrackingNo(),
                shipment.getStatus().code(), shipment.getShippedAt(), shipment.getReceivedAt(), items);
    }

    private String successPayload(ReturnShipment shipment, String aftersaleNo) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("aftersaleNo", aftersaleNo);
        data.put("returnNo", shipment.getReturnNo());
        data.put("returnShipmentId", shipment.getId());
        data.put("status", shipment.getStatus().code());
        return toJson(data);
    }

    private Map<String, Object> returnShippedPayload(AftersaleOrder order, ReturnShipment shipment) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("aftersaleNo", order.getAftersaleNo());
        data.put("orderNo", order.getOrderNo());
        data.put("userId", order.getUserId());
        data.put("shopId", order.getShopId());
        data.put("status", order.getStatus().code());
        data.put("returnNo", shipment.getReturnNo());
        data.put("carrierCode", shipment.getCarrierCode());
        data.put("carrierName", shipment.getCarrierName());
        data.put("trackingNo", shipment.getTrackingNo());
        data.put("shippedAt", shipment.getShippedAt() == null ? null : shipment.getShippedAt().toString());
        data.put("items", shipment.getItems().stream()
                .map(item -> Map.of("aftersaleItemId", item.getAftersaleItemId(),
                        "returnQty", item.getReturnQty()))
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
