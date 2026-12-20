package com.kemall.fulfill.fulfillment.infrastructure.messaging;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.fulfill.fulfillment.application.dto.OrderPaidCommand;
import com.kemall.fulfill.fulfillment.application.service.FulfillmentCreateAppService;
import com.kemall.fulfill.fulfillment.domain.exception.FulfillBusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 订单已支付事件消费者（交易服务 Outbox 投递，创建履约单）。
 *
 * <p>事件契约（{@code trade-order-paid}）：
 * {@code {"tenantId":1,"shopId":2,"orderId":123,"orderNo":"TO...","userId":9,"currency":"CNY",
 * "paidAmount":9900,"paidAtMillis":...,"items":[{"orderItemId":11,"skuId":21,"spuName":"...",
 * "skuName":"...","skuSpec":{...},"quantity":2,"unitPrice":4950}],
 * "receiver":{"receiverName":"...","receiverPhone":"...","address":"...",...}}}。</p>
 *
 * <p>幂等：履约侧以 {@code uk_tenant_order(tenant_id, order_id)} 判重，重复投递只会建一张履约单；
 * 不可重试的业务拒绝（载荷/地址不合法）记录日志后 ack，基础设施类失败不 ack 交由容器重投。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderPaidConsumer {

    public static final String TOPIC = "trade-order-paid";

    private final FulfillmentCreateAppService fulfillmentCreateAppService;

    private final ObjectMapper objectMapper;

    @KafkaListener(topics = TOPIC)
    public void onMessage(ConsumerRecord<String, String> record, Acknowledgment acknowledgment)
            throws Exception {
        JsonNode payload = objectMapper.readTree(record.value());
        String orderNo = payload.path("orderNo").asText();
        if (orderNo.isBlank()) {
            log.warn("[FULFILL][KAFKA] 订单已支付事件缺少 orderNo，忽略 offset={}", record.offset());
            acknowledgment.acknowledge();
            return;
        }
        try {
            String fulfillmentNo = fulfillmentCreateAppService.createFromOrderPaid(toCommand(payload));
            acknowledgment.acknowledge();
            log.info("[FULFILL][KAFKA] 订单已支付事件处理完成 orderNo={} fulfillmentNo={}",
                    orderNo, fulfillmentNo);
        } catch (FulfillBusinessException e) {
            // 不可重试的业务拒绝：记日志并提交位点，避免毒消息反复消费
            log.error("[FULFILL][KAFKA] 履约单创建被拒绝 orderNo={} code={} msg={}",
                    orderNo, e.getCode(), e.getMessage());
            acknowledgment.acknowledge();
        }
    }

    private OrderPaidCommand toCommand(JsonNode payload) {
        return new OrderPaidCommand(
                payload.path("tenantId").asLong(),
                payload.path("shopId").asLong(),
                payload.path("orderId").asLong(),
                payload.path("orderNo").asText(),
                payload.path("userId").asLong(),
                payload.path("currency").asText(null),
                payload.path("paidAmount").asLong(),
                payload.hasNonNull("paidAtMillis") ? payload.path("paidAtMillis").asLong() : null,
                toItems(payload.path("items")),
                toReceiver(payload.path("receiver")));
    }

    private List<OrderPaidCommand.Item> toItems(JsonNode itemsNode) {
        List<OrderPaidCommand.Item> items = new ArrayList<>();
        if (itemsNode == null || !itemsNode.isArray()) {
            return items;
        }
        for (JsonNode line : itemsNode) {
            items.add(new OrderPaidCommand.Item(
                    line.path("orderItemId").asLong(),
                    line.path("skuId").asLong(),
                    textOrNull(line.path("spuName")),
                    textOrNull(line.path("skuName")),
                    jsonTextOrNull(line.path("skuSpec")),
                    line.path("quantity").asLong()));
        }
        return items;
    }

    private OrderPaidCommand.Receiver toReceiver(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull() || node.isEmpty()) {
            return null;
        }
        return new OrderPaidCommand.Receiver(
                textOrNull(node.path("receiverName")),
                textOrNull(node.path("receiverPhone")),
                textOrNull(node.path("country")),
                textOrNull(node.path("state")),
                textOrNull(node.path("city")),
                textOrNull(node.path("district")),
                textOrNull(node.path("address")),
                textOrNull(node.path("postalCode")));
    }

    private String textOrNull(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return null;
        }
        String value = node.asText();
        return value == null || value.isBlank() ? null : value;
    }

    /**
     * 规格快照列是 JSON：上游可能传 JSON 文本，也可能直接传对象，统一转成 JSON 原文。
     */
    private String jsonTextOrNull(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return null;
        }
        String value = node.isTextual() ? node.asText() : node.toString();
        return value == null || value.isBlank() ? null : value;
    }
}
