package com.kemall.pay.payment.infrastructure.gateway;

import com.kemall.pay.payment.domain.gateway.PayProviderGateway;
import com.kemall.pay.payment.domain.gateway.ProviderExecuteRequest;
import com.kemall.pay.payment.domain.gateway.ProviderExecuteResult;
import com.kemall.pay.payment.domain.gateway.ProviderRefundRequest;
import com.kemall.pay.payment.domain.gateway.ProviderRefundResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 桩支付通道实现：按配置返回 SUCCESS/FAILED/UNKNOWN，可配延迟模拟通道耗时。
 *
 * <p>开发期用于驱动「发起支付 → 通道回调 → 事件投递 → 交易侧入账」的完整链路联调。
 * 真实通道适配器（微信/支付宝/账户服务）在后续阶段实现。</p>
 *
 * <p>配置项：</p>
 * <ul>
 *   <li>{@code pay.provider.stub.outcome} — SUCCESS / FAILED / UNKNOWN（默认 SUCCESS）</li>
 *   <li>{@code pay.provider.stub.delay-ms} — 模拟延迟毫秒数（默认 0）</li>
 * </ul>
 */
@Slf4j
@Component
public class StubPayProviderGateway implements PayProviderGateway {

    /** 支付通道类型占位：桩实现固定使用 STUB */
    public static final String PROVIDER_TYPE_STUB = "STUB";

    @Value("${pay.provider.stub.outcome:SUCCESS}")
    private String outcome;

    @Value("${pay.provider.stub.delay-ms:0}")
    private long delayMs;

    @Override
    public ProviderExecuteResult execute(ProviderExecuteRequest request) {
        if (delayMs > 0) {
            try {
                Thread.sleep(delayMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                log.warn("[PAY][PROVIDER] 桩通道延迟被打断 requestNo={}", request.getRequestNo());
            }
        }
        Map<String, Object> raw = new LinkedHashMap<>();
        raw.put("providerType", PROVIDER_TYPE_STUB);
        raw.put("requestNo", request.getRequestNo());
        raw.put("paymentNo", request.getPaymentNo());
        raw.put("attemptNo", request.getAttemptNo());
        raw.put("amount", request.getAmount());
        raw.put("executedAt", Instant.now().toString());
        String rawJson = "{" +
                "\"providerType\":\"STUB\"," +
                "\"requestNo\":\"" + request.getRequestNo() + "\"," +
                "\"paymentNo\":\"" + request.getPaymentNo() + "\"," +
                "\"attemptNo\":" + request.getAttemptNo() + "," +
                "\"amount\":" + request.getAmount() + "," +
                "\"executedAt\":\"" + Instant.now() + "\"" +
                "}";
        log.info("[PAY][PROVIDER] 桩通道执行 requestNo={} paymentNo={} outcome={}",
                request.getRequestNo(), request.getPaymentNo(), outcome);
        return switch (outcome.toUpperCase()) {
            case "FAILED" -> ProviderExecuteResult.failed("STUB_PAY_FAILED",
                    "桩通道配置返回失败", rawJson);
            case "UNKNOWN" -> ProviderExecuteResult.unknown(rawJson);
            default -> ProviderExecuteResult.success("STUB-TXN-" + request.getRequestNo(), rawJson);
        };
    }

    @Override
    public ProviderRefundResult refund(ProviderRefundRequest request) {
        if (delayMs > 0) {
            try {
                Thread.sleep(delayMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                log.warn("[PAY][PROVIDER] 桩通道退款延迟被打断 requestNo={}", request.getRequestNo());
            }
        }
        String rawJson = "{" +
                "\"providerType\":\"STUB\"," +
                "\"operation\":\"REFUND\"," +
                "\"requestNo\":\"" + request.getRequestNo() + "\"," +
                "\"refundNo\":\"" + request.getRefundNo() + "\"," +
                "\"paymentNo\":\"" + request.getPaymentNo() + "\"," +
                "\"attemptNo\":" + request.getAttemptNo() + "," +
                "\"amount\":" + request.getAmount() + "," +
                "\"executedAt\":\"" + Instant.now() + "\"" +
                "}";
        log.info("[PAY][PROVIDER] 桩通道退款执行 requestNo={} refundNo={} outcome={}",
                request.getRequestNo(), request.getRefundNo(), outcome);
        return switch (outcome.toUpperCase()) {
            case "FAILED" -> ProviderRefundResult.failed("STUB_REFUND_FAILED",
                    "桩通道配置返回退款失败", rawJson);
            case "UNKNOWN" -> ProviderRefundResult.unknown(rawJson);
            default -> ProviderRefundResult.success("STUB-RF-" + request.getRequestNo(), rawJson);
        };
    }
}
