package com.kemall.product.attribute.application.support;

import com.kemall.common.security.context.LoginUser;
import com.kemall.common.security.context.UserContext;
import com.kemall.product.attribute.domain.exception.AttributeBusinessException;
import com.kemall.product.attribute.domain.exception.AttributeErrorCode;

/**
 * 属性模块工作空间校验。
 */
public final class AttributeScopeFactory {

    private AttributeScopeFactory() {
    }

    /** 平台属性管理：必须处于平台工作空间，作用域固定为平台。 */
    public static ManagementScope requirePlatform() {
        LoginUser principal = UserContext.required();
        if (!principal.inPlatformWorkspace()) {
            throw new AttributeBusinessException(AttributeErrorCode.ATTRIBUTE_SCOPE_REQUIRED);
        }
        return new ManagementScope(1, 0L, 0L);
    }

    /** 店铺属性管理 / 分类属性 / SPU 属性值：必须处于店铺工作空间。 */
    public static ShopScope requireShop() {
        LoginUser principal = UserContext.required();
        Long tenantId = principal.getTenantId();
        Long shopId = principal.getShopId();
        if (tenantId == null || tenantId <= 0 || shopId == null || shopId <= 0) {
            throw new AttributeBusinessException(AttributeErrorCode.SPU_ATTRIBUTE_VALUE_SCOPE_REQUIRED);
        }
        return new ShopScope(tenantId, shopId);
    }

    /** 属性管理作用域（平台或店铺，精确隔离）。 */
    public record ManagementScope(int scope, long tenantId, long shopId) {
    }

    /** 店铺作用域。 */
    public record ShopScope(long tenantId, long shopId) {

        /** 转为店铺属性管理作用域。 */
        public ManagementScope toManagement() {
            return new ManagementScope(2, tenantId, shopId);
        }
    }
}
