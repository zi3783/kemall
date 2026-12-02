package com.kemall.product.sku.application.support;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * SKU 数据权限判定（成本价读写）。
 *
 * <p>权限集合由 common-security 的 LazyAuthoritySet 提供，首次访问时从 Redis 加载。</p>
 */
@Component
public class SkuAbilityChecker {

    public static final String COST_READ = "product:shop:spu:sku:cost:read";

    public static final String COST_UPDATE = "product:shop:spu:sku:cost:update";

    public boolean canReadCost() {
        return hasAuthority(COST_READ);
    }

    public boolean canUpdateCost() {
        return hasAuthority(COST_UPDATE);
    }

    private boolean hasAuthority(String authority) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(authority::equals);
    }
}
