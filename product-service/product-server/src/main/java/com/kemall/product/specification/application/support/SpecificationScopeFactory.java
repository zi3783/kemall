package com.kemall.product.specification.application.support;

import com.kemall.common.security.context.WorkspaceContexts;
import com.kemall.product.specification.domain.exception.SpecificationBusinessException;
import com.kemall.product.specification.domain.exception.SpecificationErrorCode;

/**
 * 规格模块工作空间校验（规格均为店铺空间能力）。
 */
public final class SpecificationScopeFactory {

    private SpecificationScopeFactory() {
    }

    public static ShopScope requireShop() {
        return WorkspaceContexts.currentShop()
                .map(scope -> new ShopScope(scope.tenantId(), scope.shopId()))
                .orElseThrow(() -> new SpecificationBusinessException(SpecificationErrorCode.SPEC_SCOPE_REQUIRED));
    }

    public record ShopScope(long tenantId, long shopId) {
    }
}
