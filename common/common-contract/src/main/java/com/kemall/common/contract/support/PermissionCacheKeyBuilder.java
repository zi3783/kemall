package com.kemall.common.contract.support;

import com.kemall.common.contract.constant.PermissionCacheKeys;

/**
 * 权限缓存 key 构造器（签发方与各服务共用，保证 key 不漂移）。
 * <p>
 * workspace 推断规则与签发方 {@code PermissionScopeFactory} 保持一致：
 * <ul>
 *   <li>platformMemberId != null → PLATFORM（tenantId 记 0，memberId 记空）</li>
 *   <li>shopId != null && shopId > 0 → SHOP</li>
 *   <li>tenantId != null → TENANT</li>
 *   <li>否则 → NONE</li>
 * </ul>
 */
public final class PermissionCacheKeyBuilder {

    private PermissionCacheKeyBuilder() {
    }

    /**
     * 构造缓存逻辑 key：{@code sessionId:workspace:tenantId:memberId:platformMemberId}。
     */
    public static String cacheKey(String sessionId,
                                  Long tenantId,
                                  Long shopId,
                                  Long memberId,
                                  Long platformMemberId) {
        Resolved resolved = resolve(tenantId, shopId, memberId, platformMemberId);
        return sessionId
                + ":" + resolved.workspace()
                + ":" + nullSafe(resolved.tenantId())
                + ":" + nullSafe(resolved.memberId())
                + ":" + nullSafe(resolved.platformMemberId());
    }

    /**
     * 构造 Redis 物理 key：{@code iam:perm:{version}:{cacheKey}}。
     */
    public static String entryKey(String version, String cacheKey) {
        return PermissionCacheKeys.ENTRY_PREFIX + version + ":" + cacheKey;
    }

    private static Resolved resolve(Long tenantId, Long shopId,
                                    Long memberId, Long platformMemberId) {
        if (platformMemberId != null) {
            return new Resolved("PLATFORM", 0L, null, platformMemberId);
        }
        if (shopId != null && shopId > 0) {
            return new Resolved("SHOP", tenantId, memberId, null);
        }
        if (tenantId != null) {
            return new Resolved("TENANT", tenantId, memberId, null);
        }
        return new Resolved("NONE", null, null, null);
    }

    private static String nullSafe(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private record Resolved(String workspace, Long tenantId, Long memberId, Long platformMemberId) {
    }
}
