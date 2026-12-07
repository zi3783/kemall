package com.kemall.product.spu.application.support;

import com.kemall.common.security.context.WorkspaceContexts;
import com.kemall.product.spu.domain.exception.SpuBusinessException;
import com.kemall.product.spu.domain.exception.SpuErrorCode;

/**
 * SPU 模块工作空间校验（SPU 均为店铺空间能力）。
 */
public final class SpuScopeFactory {

    private SpuScopeFactory() {
    }

    public static ShopScope requireShop() {
        return WorkspaceContexts.currentShop()
                .map(scope -> new ShopScope(scope.tenantId(), scope.shopId()))
                .orElseThrow(() -> new SpuBusinessException(SpuErrorCode.SPU_SCOPE_REQUIRED));
    }

    public record ShopScope(long tenantId, long shopId) {
    }
}
