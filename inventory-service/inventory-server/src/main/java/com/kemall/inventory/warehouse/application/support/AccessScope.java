package com.kemall.inventory.warehouse.application.support;

import com.kemall.common.contract.error.BusinessException;
import com.kemall.common.contract.error.ErrorCodes;
import com.kemall.common.security.context.LoginUser;
import com.kemall.common.security.context.UserContext;

/**
 * 访问作用域：从登录上下文解析租户与店铺。
 *
 * <p>租户工作区 {@code shopId=null} 视为 0（租户共享作用域）。</p>
 */
public record AccessScope(long tenantId, long shopId) {

    public static AccessScope current() {
        LoginUser user = UserContext.current()
                .orElseThrow(() -> new BusinessException(ErrorCodes.UNAUTHORIZED));
        Long tenantId = user.getTenantId();
        if (tenantId == null) {
            throw new BusinessException(ErrorCodes.UNAUTHORIZED);
        }
        long shopId = user.getShopId() == null ? 0L : user.getShopId();
        return new AccessScope(tenantId, shopId);
    }
}
