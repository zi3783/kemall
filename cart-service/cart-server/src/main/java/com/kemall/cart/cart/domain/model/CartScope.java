package com.kemall.cart.cart.domain.model;

import com.kemall.cart.cart.domain.exception.CartBusinessException;
import com.kemall.cart.cart.domain.exception.CartErrorCode;

import java.util.Locale;

/**
 * 购物车作用域：一个用户在一个租户、店铺、币种下唯一一辆购物车。
 *
 * <p>user_id 只能来自登录上下文，tenantId/shopId/currency 来自请求并经业务校验。</p>
 */
public record CartScope(long userId, long tenantId, long shopId, String currency) {

    public static final String DEFAULT_CURRENCY = "CNY";

    private static final String CURRENCY_PATTERN = "^[A-Z]{3}$";

    public CartScope {
        if (userId <= 0 || tenantId <= 0 || shopId <= 0) {
            throw new CartBusinessException(CartErrorCode.CART_SCOPE_INVALID);
        }
        if (currency == null || !currency.matches(CURRENCY_PATTERN)) {
            throw new CartBusinessException(CartErrorCode.CART_CURRENCY_INVALID);
        }
    }

    /**
     * 归一化请求参数：tenantId/shopId 必填，currency 缺省 CNY。
     */
    public static CartScope of(long userId, Long tenantId, Long shopId, String currency) {
        if (tenantId == null || shopId == null) {
            throw new CartBusinessException(CartErrorCode.CART_SCOPE_INVALID);
        }
        String normalized = currency != null && !currency.isBlank()
                ? currency.trim().toUpperCase(Locale.ROOT)
                : DEFAULT_CURRENCY;
        return new CartScope(userId, tenantId, shopId, normalized);
    }
}
