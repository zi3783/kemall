package com.kemall.inventory.stock.domain.model;

/**
 * 库存归属坐标（唯一键：tenant_id + shop_id + sku_id + warehouse_id）。
 *
 * <p>多行锁排序约定：按 {@code (tenantId, shopId, skuId, warehouseId)} 升序。</p>
 *
 * @param tenantId    租户
 * @param shopId      库存归属店铺（0=租户共享）
 * @param skuId       SKU
 * @param warehouseId 仓库
 */
public record StockKey(long tenantId, long shopId, long skuId, long warehouseId)
        implements Comparable<StockKey> {

    @Override
    public int compareTo(StockKey other) {
        int c = Long.compare(tenantId, other.tenantId);
        if (c != 0) {
            return c;
        }
        c = Long.compare(shopId, other.shopId);
        if (c != 0) {
            return c;
        }
        c = Long.compare(skuId, other.skuId);
        if (c != 0) {
            return c;
        }
        return Long.compare(warehouseId, other.warehouseId);
    }
}
