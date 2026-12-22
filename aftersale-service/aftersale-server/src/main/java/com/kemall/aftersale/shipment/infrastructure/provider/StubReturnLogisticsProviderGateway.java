package com.kemall.aftersale.shipment.infrastructure.provider;

import com.kemall.aftersale.aftersale.domain.exception.AftersaleBusinessException;
import com.kemall.aftersale.aftersale.domain.exception.AftersaleErrorCode;
import com.kemall.aftersale.shipment.domain.gateway.ReturnLogisticsProviderGateway;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * 退货物流服务商桩实现（V1 仅回调验签，不主动查询外网）。
 *
 * <p>回调验签：HMAC-SHA256(rawBody, callback-secret)，签名十六进制放
 * {@code X-Logistics-Signature} 头。secret 由配置注入，默认桩密钥。</p>
 */
@Slf4j
@Component
public class StubReturnLogisticsProviderGateway implements ReturnLogisticsProviderGateway {

    private static final String HMAC_ALGORITHM = "HmacSHA256";

    private final String callbackSecret;

    public StubReturnLogisticsProviderGateway(
            @Value("${aftersale.logistics.provider.stub.callback-secret:kemall-aftersale-stub-secret}")
            String callbackSecret) {
        this.callbackSecret = callbackSecret;
    }

    @Override
    public void verifyCallback(String rawBody, String signature) {
        if (signature == null || signature.isBlank()) {
            throw new AftersaleBusinessException(AftersaleErrorCode.LOGISTICS_SIGNATURE_INVALID,
                    java.util.Map.of("reason", "missing signature"));
        }
        byte[] expected = hmacHex(rawBody == null ? "" : rawBody).getBytes(StandardCharsets.UTF_8);
        byte[] actual = signature.trim().toLowerCase().getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(expected, actual)) {
            throw new AftersaleBusinessException(AftersaleErrorCode.LOGISTICS_SIGNATURE_INVALID,
                    java.util.Map.of("reason", "signature mismatch"));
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
            throw new AftersaleBusinessException(AftersaleErrorCode.LOGISTICS_SIGNATURE_INVALID,
                    java.util.Map.of("reason", "hmac unavailable"));
        }
    }
}
