package com.kemall.fulfill.fulfillment.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.fulfill.fulfillment.application.dto.OrderPaidCommand;
import com.kemall.fulfill.fulfillment.domain.exception.FulfillBusinessException;
import com.kemall.fulfill.fulfillment.domain.exception.FulfillErrorCode;
import com.kemall.fulfill.fulfillment.domain.model.FulfillmentOrder;
import com.kemall.fulfill.fulfillment.domain.model.FulfillmentOrderItem;
import com.kemall.fulfill.fulfillment.domain.model.FulfillmentReceiver;
import com.kemall.fulfill.fulfillment.domain.repository.FulfillmentOrderRepository;
import com.kemall.fulfill.outbox.application.service.OutboxImmediateTrigger;
import com.kemall.fulfill.outbox.domain.model.OutboxMessage;
import com.kemall.fulfill.outbox.domain.repository.OutboxRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 履约单创建应用服务（消费交易 ORDER_PAID 事件）。
 *
 * <p>幂等由三层保证：消费前按 {@code uk_tenant_order} 预检、唯一键冲突兜底、
 * 重复投递时直接跳过；建单与 Outbox 事件写入同一本地事务。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FulfillmentCreateAppService {

    /** 履约单号前缀（FO + 雪花ID） */
    private static final String FULFILLMENT_NO_PREFIX = "FO";

    private final FulfillmentOrderRepository fulfillmentOrderRepository;

    private final OutboxRepository outboxRepository;

    private final OutboxImmediateTrigger outboxImmediateTrigger;

    private final ObjectMapper objectMapper;

    /**
     * 由订单已支付事件创建履约单（幂等）。
     *
     * @return 新建的履约单号；重复事件返回 null
     */
    @Transactional(rollbackFor = Exception.class)
    public String createFromOrderPaid(OrderPaidCommand command) {
        validate(command);
        if (fulfillmentOrderRepository.existsByOrderId(command.tenantId(), command.orderId())) {
            log.info("[FULFILL] 订单已建履约单，幂等跳过 tenantId={} orderNo={} orderId={}",
                    command.tenantId(), command.orderNo(), command.orderId());
            return null;
        }
        long fulfillmentOrderId = IdWorker.getId();
        String fulfillmentNo = FULFILLMENT_NO_PREFIX + fulfillmentOrderId;
        FulfillmentOrder order = FulfillmentOrder.create(fulfillmentOrderId, command.tenantId(),
                command.shopId(), fulfillmentNo, command.orderId(), command.orderNo(), command.userId(),
                buildItems(command, fulfillmentOrderId), buildReceiver(command), null);
        try {
            fulfillmentOrderRepository.save(order);
        } catch (DuplicateKeyException e) {
            // 并发重复消费：uk_tenant_order 兜底，另一条消息已建单
            log.info("[FULFILL] 履约单并发重复创建，幂等忽略 tenantId={} orderNo={}",
                    command.tenantId(), command.orderNo());
            return null;
        }
        outboxRepository.save(OutboxMessage.fulfillmentCreated(
                OutboxMessage.fulfillmentCreatedEventId(fulfillmentNo), command.tenantId(),
                command.shopId(), fulfillmentOrderId, fulfillmentNo, toPayload(order)));
        outboxImmediateTrigger.trigger();
        log.info("[FULFILL] 履约单创建完成 fulfillmentNo={} orderNo={} totalQuantity={}",
                fulfillmentNo, command.orderNo(), order.getTotalQuantity());
        return fulfillmentNo;
    }

    /**
     * 明细按 orderItemId 升序构造（多记录写库稳定排序，防死锁约定）。
     */
    private List<FulfillmentOrderItem> buildItems(OrderPaidCommand command, long fulfillmentOrderId) {
        List<OrderPaidCommand.Item> lines = new ArrayList<>(command.items());
        lines.sort(Comparator.comparingLong(OrderPaidCommand.Item::orderItemId));
        List<FulfillmentOrderItem> items = new ArrayList<>(lines.size());
        for (OrderPaidCommand.Item line : lines) {
            items.add(FulfillmentOrderItem.create(IdWorker.getId(), command.tenantId(), command.shopId(),
                    fulfillmentOrderId, command.orderId(), line.orderItemId(), line.skuId(),
                    line.spuName(), line.skuName(), line.skuSpecJson(), line.quantity()));
        }
        return items;
    }

    private FulfillmentReceiver buildReceiver(OrderPaidCommand command) {
        OrderPaidCommand.Receiver receiver = command.receiver();
        return FulfillmentReceiver.create(command.tenantId(), command.shopId(), command.orderId(),
                receiver.receiverName(), receiver.receiverPhone(), receiver.country(), receiver.state(),
                receiver.city(), receiver.district(), receiver.address(), receiver.postalCode());
    }

    private void validate(OrderPaidCommand command) {
        if (command == null || command.tenantId() <= 0 || command.shopId() <= 0 || command.orderId() <= 0
                || command.userId() <= 0 || isBlank(command.orderNo())) {
            throw new FulfillBusinessException(FulfillErrorCode.FULFILLMENT_PAYLOAD_INVALID,
                    Map.of("rule", "tenantId/shopId/orderId/userId/orderNo required"));
        }
        if (command.items() == null || command.items().isEmpty()) {
            throw new FulfillBusinessException(FulfillErrorCode.FULFILLMENT_PAYLOAD_INVALID,
                    Map.of("rule", "items required", "orderNo", command.orderNo()));
        }
        for (OrderPaidCommand.Item line : command.items()) {
            if (line.orderItemId() <= 0 || line.skuId() <= 0 || line.quantity() <= 0) {
                throw new FulfillBusinessException(FulfillErrorCode.FULFILLMENT_ITEM_INVALID,
                        Map.of("orderNo", command.orderNo(),
                                "orderItemId", String.valueOf(line.orderItemId())));
            }
        }
        OrderPaidCommand.Receiver receiver = command.receiver();
        if (receiver == null || isBlank(receiver.receiverName()) || isBlank(receiver.receiverPhone())
                || isBlank(receiver.address())) {
            throw new FulfillBusinessException(FulfillErrorCode.FULFILLMENT_RECEIVER_REQUIRED,
                    Map.of("orderNo", command.orderNo()));
        }
    }

    private String toPayload(FulfillmentOrder order) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("tenantId", order.getTenantId());
        payload.put("shopId", order.getShopId());
        payload.put("fulfillmentOrderId", order.getId());
        payload.put("fulfillmentNo", order.getFulfillmentNo());
        payload.put("orderId", order.getOrderId());
        payload.put("orderNo", order.getOrderNo());
        payload.put("userId", order.getUserId());
        payload.put("status", order.getStatus().code());
        payload.put("totalQuantity", order.getTotalQuantity());
        List<Map<String, Object>> items = new ArrayList<>();
        for (FulfillmentOrderItem item : order.getItems()) {
            Map<String, Object> line = new LinkedHashMap<>();
            line.put("orderItemId", item.getOrderItemId());
            line.put("skuId", item.getSkuId());
            line.put("requiredQuantity", item.getRequiredQuantity());
            items.add(line);
        }
        payload.put("items", items);
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            throw new FulfillBusinessException(FulfillErrorCode.FULFILLMENT_PAYLOAD_INVALID,
                    Map.of("rule", "event serialize failed", "orderNo", String.valueOf(order.getOrderNo())));
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
