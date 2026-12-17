package com.kemall.pay.payment.domain.service;

import com.kemall.pay.payment.domain.exception.PayBusinessException;
import com.kemall.pay.payment.domain.exception.PayErrorCode;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;

/**
 * 幂等请求摘要。
 *
 * <p>摘要只覆盖<b>业务身份</b>，不覆盖可变参数（如关闭原因），
 * 避免同一订单因不同取消原因被误判为「同键不同请求」。</p>
 */
public final class IdempotencyDomainService {

    private IdempotencyDomainService() {
    }

    /**
     * 计算 SHA-256（十六进制小写），字段以 {@code |} 拼接。
     */
    public static String hashRequest(String... parts) {
        if (parts == null || parts.length == 0) {
            throw new PayBusinessException(PayErrorCode.PAY_ORDER_REQUIRED, Map.of("rule", "hash parts required"));
        }
        String canonical = String.join("|", parts);
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashed);
        } catch (NoSuchAlgorithmException e) {
            throw new PayBusinessException(PayErrorCode.PAY_ORDER_REQUIRED,
                    Map.of("rule", "SHA-256 unavailable"));
        }
    }
}
