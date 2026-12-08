package com.kemall.inventory.warehouse.infrastructure.persistence.entity;

import lombok.Data;

/**
 * 店铺可用仓库视图行（binding ⋈ warehouse 查询结果）。
 */
@Data
public class ShopWarehouseViewPO {

    private Long bindingId;

    private Long warehouseId;

    private String warehouseCode;

    private String warehouseName;

    private Integer warehouseType;

    private Integer priority;

    private Integer isDefault;
}
