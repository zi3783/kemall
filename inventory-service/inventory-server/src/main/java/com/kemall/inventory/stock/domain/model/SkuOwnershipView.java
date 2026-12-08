package com.kemall.inventory.stock.domain.model;

/**
 * SKU 归属视图（库存校验所需的最小字段）。
 *
 * @param skuId     SKU ID
 * @param tenantId  SKU 租户归属
 * @param shopId    SKU 店铺归属（0=租户共用商品，N=店铺私有商品）
 * @param skuStatus SKU 状态
 */
public record SkuOwnershipView(
        Long skuId,
        Long tenantId,
        Long shopId,
        Integer skuStatus) {
}
