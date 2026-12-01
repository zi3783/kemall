package com.kemall.product.brand.application.support;

/**
 * 品牌数据作用域。
 *
 * <p>平台品牌：brandScope=1、tenantId=0；租户品牌：brandScope=2、tenantId&gt;0，shopId 固定 0，
 * 与 product_brand 的 CHECK 约束保持一致。</p>
 */
public record BrandScope(int brandScope, long tenantId) {

    public static BrandScope platform() {
        return new BrandScope(com.kemall.product.api.enums.BrandScope.PLATFORM.getCode(), 0L);
    }

    public static BrandScope tenant(long tenantId) {
        return new BrandScope(com.kemall.product.api.enums.BrandScope.TENANT.getCode(), tenantId);
    }
}
