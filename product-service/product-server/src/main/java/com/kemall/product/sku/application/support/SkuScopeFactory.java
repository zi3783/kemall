package com.kemall.product.sku.application.support;

import com.kemall.common.security.context.WorkspaceContexts;
import com.kemall.product.sku.domain.exception.SkuBusinessException;
import com.kemall.product.sku.domain.exception.SkuErrorCode;

/**
 * SKU 模块工作空间校验（SKU 均为店铺空间能力）。
 */
public final class SkuScopeFactory {

    private SkuScopeFactory() {
    }

    public static ShopScope requireShop() {
        return WorkspaceContexts.currentShop()
                .map(scope -> new ShopScope(scope.tenantId(), scope.shopId()))
                .orElseThrow(() -> new SkuBusinessException(SkuErrorCode.SKU_SCOPE_REQUIRED));
    }

    public record ShopScope(long tenantId, long shopId) {
    }
}
