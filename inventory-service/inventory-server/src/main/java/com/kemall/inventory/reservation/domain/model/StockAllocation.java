package com.kemall.inventory.reservation.domain.model;

/**
 * 库存分配结果值对象：某订单行在某仓库获得的分配量。
 *
 * @param orderLineNo 订单行号
 * @param skuId       SKU
 * @param warehouseId 仓库
 * @param stockShopId 库存归属店铺（0=租户共享）
 * @param stockId     库存行主键
 * @param quantity    分配数量（>0）
 */
public record StockAllocation(
        String orderLineNo,
        long skuId,
        long warehouseId,
        long stockShopId,
        Long stockId,
        long quantity) {
}
