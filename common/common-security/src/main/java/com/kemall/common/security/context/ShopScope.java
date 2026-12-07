package com.kemall.common.security.context;

import java.io.Serializable;

/**
 * 店铺工作空间作用域。
 *
 * @param tenantId 租户 ID，&gt;0
 * @param shopId 店铺 ID，&gt;0
 */
public record ShopScope(long tenantId, long shopId) implements Serializable {

    private static final long serialVersionUID = 1L;
}
