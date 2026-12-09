package com.kemall.inventory.reservation.domain.model;

/**
 * 预占候选库存值对象：某 SKU 在某可用仓库的当前可分配量。
 *
 * @param bindingId   绑定记录 ID（用于稳定排序）
 * @param skuId       SKU
 * @param warehouseId 仓库
 * @param stockShopId 库存归属店铺（0=租户共享）
 * @param stockId     库存行主键
 * @param availableQty 可用量（onHand - reserved - safety）
 * @param priority    绑定优先级（越小越优先）
 * @param isDefault   是否默认仓
 */
public record AllocationCandidate(
        Long bindingId,
        long skuId,
        long warehouseId,
        long stockShopId,
        Long stockId,
        long availableQty,
        Integer priority,
        Boolean isDefault) {
}
