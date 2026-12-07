package com.kemall.product.brand.application.support;

import com.kemall.common.security.context.LoginUser;
import com.kemall.common.security.context.UserContext;
import com.kemall.product.brand.domain.exception.BrandBusinessException;
import com.kemall.product.brand.domain.exception.BrandErrorCode;

/**
 * 按当前工作空间解析品牌作用域。
 */
public final class BrandScopeFactory {

    private BrandScopeFactory() {
    }

    /** 平台品牌：必须处于平台工作空间。 */
    public static BrandScope requirePlatform() {
        LoginUser principal = UserContext.required();
        if (!principal.inPlatformWorkspace()) {
            throw new BrandBusinessException(BrandErrorCode.BRAND_SCOPE_REQUIRED);
        }
        return BrandScope.platform();
    }

    /** 租户品牌：必须处于租户工作空间（tenantId&gt;0 且未选定具体店铺）。 */
    public static BrandScope requireTenant() {
        LoginUser principal = UserContext.required();
        Long tenantId = principal.getTenantId();
        Long shopId = principal.getShopId();
        if (tenantId == null || tenantId <= 0 || (shopId != null && shopId > 0)) {
            throw new BrandBusinessException(BrandErrorCode.BRAND_SCOPE_REQUIRED);
        }
        return BrandScope.tenant(tenantId);
    }
}
