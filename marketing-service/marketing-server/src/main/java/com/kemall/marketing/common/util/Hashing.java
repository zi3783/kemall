package com.kemall.marketing.common.util;

import com.kemall.marketing.common.exception.MarketingBusinessException;
import com.kemall.marketing.common.exception.MarketingErrorCode;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * 请求指纹工具：生成 SHA-256 十六进制摘要，用于幂等请求内容比对。
 */
public final class Hashing {

    private Hashing() {
    }

    /**
     * 计算 SHA-256 十六进制摘要（64 位），与 coupon_operation.request_hash 的 CHAR(64) 约束对齐。
     */
    public static String sha256Hex(String raw) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(raw.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(bytes);
        } catch (NoSuchAlgorithmException e) {
            throw new MarketingBusinessException(MarketingErrorCode.COUPON_OPERATION_STATUS_INVALID, e);
        }
    }
}
