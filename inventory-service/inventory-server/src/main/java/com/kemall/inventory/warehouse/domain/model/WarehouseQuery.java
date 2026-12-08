package com.kemall.inventory.warehouse.domain.model;

/**
 * 仓库分页查询条件。
 */
public record WarehouseQuery(
        long tenantId,
        long shopId,
        WarehouseType warehouseType,
        WarehouseStatus status,
        String keyword) {
}
