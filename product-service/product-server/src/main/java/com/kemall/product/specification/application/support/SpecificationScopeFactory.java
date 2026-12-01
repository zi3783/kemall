package com.kemall.product.specification.application.support;

import com.kemall.common.security.model.LoginUser;
import com.kemall.common.security.model.UserContext;
import com.kemall.product.specification.domain.exception.SpecificationBusinessException;
import com.kemall.product.specification.domain.exception.SpecificationErrorCode;

/**
 * 规格模块工作空间校验（规格均为店铺空间能力）。
 */
public final class SpecificationScopeFactory {

    private SpecificationScopeFactory() {
    }

    public static ShopScope requireShop() {
        LoginUser principal = UserContext.required();
        Long tenantId = principal.getTenantId();
        Long shopId = principal.getShopId();
        if (tenantId == null || tenantId <= 0 || shopId == null || shopId <= 0) {
            throw new SpecificationBusinessException(SpecificationErrorCode.SPEC_SCOPE_REQUIRED);
        }
        return new ShopScope(tenantId, shopId);
    }

    public record ShopScope(long tenantId, long shopId) {
    }
}
