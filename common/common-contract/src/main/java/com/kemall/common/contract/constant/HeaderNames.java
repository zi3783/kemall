package com.kemall.common.contract.constant;

/**
 * 网关注入的内部上下文请求头。
 */
public final class HeaderNames {

    public static final String USER_ID = "X-User-Id";
    public static final String SESSION_ID = "X-Session-Id";
    public static final String TENANT_ID = "X-Tenant-Id";
    public static final String SHOP_ID = "X-Shop-Id";
    public static final String MEMBER_ID = "X-Member-Id";
    public static final String PLATFORM_MEMBER_ID = "X-Platform-Member-Id";

    private HeaderNames() {
    }
}
