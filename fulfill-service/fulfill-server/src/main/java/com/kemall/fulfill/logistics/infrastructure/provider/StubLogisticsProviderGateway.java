package com.kemall.fulfill.logistics.infrastructure.provider;

import com.kemall.fulfill.fulfillment.domain.exception.FulfillBusinessException;
import com.kemall.fulfill.fulfillment.domain.exception.FulfillErrorCode;
import com.kemall.fulfill.logistics.domain.gateway.LogisticsProviderEvent;
import com.kemall.fulfill.logistics.domain.gateway.LogisticsProviderGateway;
import com.kemall.fulfill.logistics.domain.gateway.LogisticsProviderQuery;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 物流服务商桩实现：不发外网请求，按发货时间生成可回放的确定性节点。
 *
 * <p>确定性保证了「主动同步」可重复执行：同一包裹多次查询得到相同事件，
 * 由事件指纹唯一键去重。回调验签使用 HMAC-SHA256(rawBody, callback-secret)，
 * 签名以十六进制放在 {@code X-Logistics-Signature} 头。</p>
 */
@Slf4j
@Component
public class StubLogisticsProviderGateway implements LogisticsProviderGateway {

    private static final String HMAC_ALGORITHM = "HmacSHA256";

    private final boolean enabled;

    private final String callbackSecret;

    public StubLogisticsProviderGateway(
            @Value("${fulfill.logistics.provider.stub.enabled:true}") boolean enabled,
            @Value("${fulfill.logistics.provider.stub.callback-secret:kemall-fulfill-stub-secret}")
            String callbackSecret) {
        this.enabled = enabled;
        this.callbackSecret = callbackSecret;
    }

    @Override
    public List<LogisticsProviderEvent> query(LogisticsProviderQuery query) {
        if (!enabled) {
            throw new FulfillBusinessException(FulfillErrorCode.LOGISTICS_PROVIDER_UNAVAILABLE,
                    Map.of("reason", "stub provider disabled"));
        }
        // 以发货时间为基准生成确定性节点，保证重复同步结果一致（由事件指纹去重）
        LocalDateTime base = query.shippedAt() == null ? LocalDateTime.now() : query.shippedAt();
        log.info("[FULFILL][LOGISTICS] 桩服务商查询轨迹 carrierCode={} trackingNo={}",
                query.carrierCode(), query.trackingNo());
        return List.of(
                new LogisticsProviderEvent(null, "COLLECTED", "包裹已揽收",
                        "杭州市西湖区揽收点", base.plusHours(1).withNano(0)),
                new LogisticsProviderEvent(null, "IN_TRANSIT", "运输中，已到达宁波转运中心",
                        "宁波转运中心", base.plusHours(6).withNano(0)),
                new LogisticsProviderEvent(null, "OUT_FOR_DELIVERY", "派送中，快递员正在派送",
                        "宁波市鄞州区", base.plusHours(20).withNano(0)));
    }

    @Override
    public void verifyCallback(String rawBody, String signature) {
        if (signature == null || signature.isBlank()) {
            throw new FulfillBusinessException(FulfillErrorCode.LOGISTICS_SIGNATURE_INVALID,
                    Map.of("reason", "missing signature"));
        }
        byte[] expected = hmacHex(rawBody == null ? "" : rawBody).getBytes(StandardCharsets.UTF_8);
        byte[] actual = signature.trim().toLowerCase().getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(expected, actual)) {
            throw new FulfillBusinessException(FulfillErrorCode.LOGISTICS_SIGNATURE_INVALID,
                    Map.of("reason", "signature mismatch"));
        }
    }

    private String hmacHex(String body) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(callbackSecret.getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM));
            byte[] hashed = mac.doFinal(body.getBytes(StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder(hashed.length * 2);
            for (byte b : hashed) {
                builder.append(Character.forDigit((b >> 4) & 0xF, 16));
                builder.append(Character.forDigit(b & 0xF, 16));
            }
            return builder.toString();
        } catch (Exception e) {
            throw new FulfillBusinessException(FulfillErrorCode.LOGISTICS_SIGNATURE_INVALID,
                    Map.of("reason", "hmac unavailable"));
        }
    }
}
