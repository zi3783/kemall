package com.kemall.product.category.application.support;

import com.kemall.common.security.model.LoginUser;
import com.kemall.common.security.model.UserContext;
import com.kemall.product.category.domain.exception.CategoryBusinessException;
import com.kemall.product.category.domain.exception.CategoryErrorCode;
import com.kemall.product.common.security.PrincipalHolder;

/**
 * 按当前工作空间解析分类作用域。
 */
public final class CategoryScopeFactory {

    private CategoryScopeFactory() {
    }

    /** 平台分类：必须处于平台工作空间。 */
    public static CategoryScope requirePlatform() {
        LoginUser principal = UserContext.required();
        if (!principal.inPlatformWorkspace()) {
            throw new CategoryBusinessException(CategoryErrorCode.CATEGORY_SCOPE_REQUIRED);
        }
        return CategoryScope.platform();
    }

    /** 商家分类：必须处于店铺工作空间，隔离维度取自 JWT 的 tenantId + shopId。 */
    public static CategoryScope requireShop() {
        LoginUser principal = UserContext.required();
        Long tenantId = principal.getTenantId();
        Long shopId = principal.getShopId();
        if (tenantId == null || tenantId <= 0 || shopId == null || shopId <= 0) {
            throw new CategoryBusinessException(CategoryErrorCode.CATEGORY_SCOPE_REQUIRED);
        }
        return CategoryScope.shop(tenantId, shopId);
    }
}
