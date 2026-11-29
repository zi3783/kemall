package com.kemall.common.contract.constant;

/**
 * 权限缓存 Redis key 契约（签发方写入、各服务读取共用）。
 * <p>
 * Key 设计：
 * <ul>
 *   <li>{@code iam:perm:version} —— 全局版本号，角色/权限变更时 INCR 整体失效</li>
 *   <li>{@code iam:perm:{version}:{cacheKey}} —— 权限编码 CSV</li>
 * </ul>
 * 空权限集用 {@code -} 占位，避免与"未缓存"混淆。
 */
public final class PermissionCacheKeys {

    public static final String VERSION_KEY = "iam:perm:version";
    public static final String ENTRY_PREFIX = "iam:perm:";
    public static final String EMPTY_MARK = "-";
    public static final String DEFAULT_VERSION = "0";

    private PermissionCacheKeys() {
    }
}
