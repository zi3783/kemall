package com.kemall.account.account.application.support;

import com.kemall.common.contract.util.Digests;

/**
 * 幂等请求指纹：把决定命令语义的字段按固定顺序拼接后取 SHA-256。
 *
 * <p>同键不同指纹即视为「幂等键被复用于不同请求」，直接拒绝（53022）。
 * 拼接使用不可见分隔符 {@code \u001F}，避免字段值内含分隔符造成碰撞；
 * 空值统一按空串参与，保证同一语义输入指纹稳定。</p>
 */
public final class RequestHashes {

    private static final String SEPARATOR = "\u001F";

    private RequestHashes() {
    }

    /**
     * 计算请求指纹（小写十六进制 64 位）。
     *
     * @param parts 按调用方固定顺序排列的语义字段
     */
    public static String of(Object... parts) {
        StringBuilder builder = new StringBuilder();
        if (parts != null) {
            for (int i = 0; i < parts.length; i++) {
                if (i > 0) {
                    builder.append(SEPARATOR);
                }
                builder.append(parts[i] == null ? "" : String.valueOf(parts[i]));
            }
        }
        return Digests.sha256Hex(builder.toString());
    }
}
