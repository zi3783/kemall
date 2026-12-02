package com.kemall.common.contract.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * 摘要计算工具。
 *
 * <p>纯静态方法，不依赖 Spring；可用于规格哈希、内容指纹、幂等键等场景。</p>
 */
public final class Digests {

    private Digests() {
    }

    /** 计算 UTF-8 字符串的 SHA-256，返回小写十六进制（64 字符）。 */
    public static String sha256Hex(String text) {
        return sha256Hex(text == null ? new byte[0] : text.getBytes(StandardCharsets.UTF_8));
    }

    /** 计算字节数组的 SHA-256，返回小写十六进制（64 字符）。 */
    public static String sha256Hex(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(bytes);
            StringBuilder builder = new StringBuilder(hashed.length * 2);
            for (byte b : hashed) {
                builder.append(Character.forDigit((b >> 4) & 0xF, 16));
                builder.append(Character.forDigit(b & 0xF, 16));
            }
            return builder.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }
}
