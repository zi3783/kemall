package com.kemall.pay.payment.infrastructure.messaging;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.pay.api.rpc.dto.CreatePaymentRpcRequest;
import com.kemall.pay.payment.application.service.PaymentAppService;
import com.kemall.pay.payment.domain.exception.PayBusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

/**
 * 下单支付创建事件消费者（下单 Confirm 阶段由交易服务 Outbox 投递）。
 *
 * <p>事件契约（{@code trade-order-payment-create}）：
 * {@code {"orderNo":"TO...","tenantId":1,"shopId":2,"orderId":123,
 * "paymentAmount":9900,"currency":"CNY","paymentDeadlineMillis":...,"paymentAttemptNo":1}}。</p>
 *
 * <p>幂等：以订单号为幂等键，重复投递只会得到同一支付单；
 * 业务校验类失败（不可重试）记录日志后 ack，基础设施类失败不 ack 交由容器重投。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderPaymentCreateConsumer {

    public static final String TOPIC = "trade-order-payment-create";

    private final PaymentAppService paymentAppService;

    private final ObjectMapper objectMapper;

    @KafkaListener(topics = TOPIC)
    public void onMessage(ConsumerRecord<String, String> record, Acknowledgment acknowledgment)
            throws Exception {
        JsonNode payload = objectMapper.readTree(record.value());
        String orderNo = payload.path("orderNo").asText();
        if (orderNo.isBlank()) {
            log.warn("[PAY][KAFKA] 支付创建事件缺少 orderNo，忽略 offset={}", record.offset());
            acknowledgment.acknowledge();
            return;
        }
        CreatePaymentRpcRequest request = new CreatePaymentRpcRequest();
        request.setTenantId(payload.path("tenantId").asLong());
        request.setShopId(payload.path("shopId").asLong());
        request.setOrderId(payload.path("orderId").asLong());
        request.setOrderNo(orderNo);
        request.setPaymentAmount(payload.path("paymentAmount").asLong());
        request.setCurrency(payload.path("currency").asText());
        request.setPaymentDeadlineMillis(payload.path("paymentDeadlineMillis").asLong());
        try {
            paymentAppService.createPayment(orderNo, request);
        } catch (PayBusinessException e) {
            // 不可重试的业务拒绝：记日志并提交位点，避免毒消息反复消费
            log.error("[PAY][KAFKA] 创建支付单被拒绝 orderNo={} code={} msg={}",
                    orderNo, e.getCode(), e.getMessage());
            acknowledgment.acknowledge();
            return;
        }
        acknowledgment.acknowledge();
        log.info("[PAY][KAFKA] 支付创建事件处理完成 orderNo={}", orderNo);
    }
}
