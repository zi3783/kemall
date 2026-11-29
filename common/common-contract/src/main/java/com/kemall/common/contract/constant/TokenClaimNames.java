package com.kemall.common.contract.constant;

/**
 * JWT claims 字段常量。
 */
public final class TokenClaimNames {

    public static final String SESSION_ID = "sessionId";
    public static final String TENANT_ID = "tenantId";
    public static final String SHOP_ID = "shopId";
    public static final String MEMBER_ID = "memberId";
    public static final String PLATFORM_MEMBER_ID = "platformMemberId";
    public static final String TOKEN_PURPOSE = "tokenPurpose";
    public static final String PURPOSE_ACCESS = "ACCESS";
    public static final String PURPOSE_REFRESH = "REFRESH";

    private TokenClaimNames() {
    }
}
