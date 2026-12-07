package com.kemall.common.security.context;

import com.kemall.common.contract.error.BusinessException;
import com.kemall.common.contract.error.ErrorCodes;

import java.util.Optional;

/**
 * 工作空间上下文解析工具。
 *
 * <p>只负责从 {@link UserContext} 解析作用域，不携带任何业务错误码；
 * 业务模块若需要自定义错误码，可使用 {@link #currentShop()} 自行 orElseThrow。</p>
 */
public final class WorkspaceContexts {

    private WorkspaceContexts() {
    }

    /** 当前店铺作用域；未登录或不处于店铺空间时返回 empty。 */
    public static Optional<ShopScope> currentShop() {
        return UserContext.current()
                .filter(user -> isPositive(user.getTenantId()) && isPositive(user.getShopId()))
                .map(user -> new ShopScope(user.getTenantId(), user.getShopId()));
    }

    /** 当前店铺作用域，缺失时抛出公共 40002。 */
    public static ShopScope requireShop() {
        return currentShop().orElseThrow(() -> new BusinessException(ErrorCodes.SHOP_REQUIRED));
    }

    /** 当前租户 ID（&gt;0 才返回）。 */
    public static Optional<Long> currentTenant() {
        return UserContext.current()
                .map(LoginUser::getTenantId)
                .filter(WorkspaceContexts::isPositive);
    }

    /** 是否平台工作空间（无租户且无店铺）。 */
    public static boolean isPlatformWorkspace() {
        return UserContext.current()
                .map(user -> !isPositive(user.getTenantId()) && !isPositive(user.getShopId()))
                .orElse(false);
    }

    private static boolean isPositive(Long value) {
        return value != null && value > 0;
    }
}
