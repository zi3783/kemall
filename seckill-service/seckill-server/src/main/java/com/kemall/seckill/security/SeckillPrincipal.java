package com.kemall.seckill.security;

/**
 * 反应式请求主体（来源：JWT claims）。WebFlux 下不能用 ThreadLocal，实例随 Reactor Context 传递。
 */
public record SeckillPrincipal(Long userId,
                               String sessionId,
                               Long tenantId,
                               Long shopId,
                               Long memberId,
                               Long platformMemberId,
                               String accessToken) {

    /**
     * 店铺工作空间（租户 + 店铺 + 成员）。
     */
    public boolean inShopWorkspace() {
        return tenantId != null && shopId != null && shopId > 0 && memberId != null;
    }

    /**
     * 租户工作空间（有租户、无店铺）。
     */
    public boolean inTenantWorkspace() {
        return tenantId != null && (shopId == null || shopId <= 0) && memberId != null;
    }
}
