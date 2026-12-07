package com.kemall.product.media.application.support;

import com.kemall.common.security.context.LoginUser;
import com.kemall.common.security.context.UserContext;
import com.kemall.product.media.domain.exception.MediaBusinessException;
import com.kemall.product.media.domain.exception.MediaErrorCode;

/**
 * 媒体模块工作空间校验（媒体均为店铺空间能力）。
 */
public final class MediaScopeFactory {

    private MediaScopeFactory() {
    }

    public static ShopScope requireShop() {
        LoginUser principal = UserContext.required();
        Long tenantId = principal.getTenantId();
        Long shopId = principal.getShopId();
        if (tenantId == null || tenantId <= 0 || shopId == null || shopId <= 0) {
            throw new MediaBusinessException(MediaErrorCode.MEDIA_SCOPE_REQUIRED);
        }
        return new ShopScope(tenantId, shopId);
    }

    public record ShopScope(long tenantId, long shopId) {
    }
}
