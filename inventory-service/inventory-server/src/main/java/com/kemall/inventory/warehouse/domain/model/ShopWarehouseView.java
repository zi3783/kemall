package com.kemall.inventory.warehouse.domain.model;

/**
 * 店铺可用仓库视图（绑定 ⋈ 仓库）。
 */
public record ShopWarehouseView(
        Long bindingId,
        Long warehouseId,
        String warehouseCode,
        String warehouseName,
        Integer warehouseType,
        Integer priority,
        Boolean isDefault) {
}
