package com.kemall.product.category.application.support;

import com.kemall.product.api.enums.CategoryType;

/**
 * 分类数据作用域。
 *
 * <p>平台分类：tenantId=0、shopId=0；店铺分类：tenantId&gt;0、shopId&gt;0，
 * 与 product_category 的 CHECK 约束保持一致。</p>
 */
public record CategoryScope(int categoryType, long tenantId, long shopId) {

    public static CategoryScope platform() {
        return new CategoryScope(CategoryType.PLATFORM.getCode(), 0L, 0L);
    }

    public static CategoryScope shop(long tenantId, long shopId) {
        return new CategoryScope(CategoryType.SHOP.getCode(), tenantId, shopId);
    }
}
