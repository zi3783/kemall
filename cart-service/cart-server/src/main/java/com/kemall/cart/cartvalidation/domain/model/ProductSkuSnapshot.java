package com.kemall.cart.cartvalidation.domain.model;

/**
 * 商品 SKU 快照（购物车校验输入，值对象）。
 *
 * <p>由 Dubbo RPC 适配器从 {@code ProductSkuSnapshotRpcInfo} 转换而来；
 * 本期只定义模型，不接远程调用。</p>
 */
public record ProductSkuSnapshot(
        Long skuId,
        Long spuId,
        Long tenantId,
        Long shopId,
        String skuName,
        String specJson,
        Long salePrice,
        String currency,
        Integer skuStatus,
        String spuName,
        String mainImage,
        Integer spuStatus,
        Long spuTenantId,
        Long spuShopId
) {
}
