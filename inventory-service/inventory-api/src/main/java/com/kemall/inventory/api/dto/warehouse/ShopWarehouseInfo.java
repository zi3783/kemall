package com.kemall.inventory.api.dto.warehouse;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 店铺可用 / 默认仓库视图。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ShopWarehouseInfo implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long bindingId;

    private Long warehouseId;

    private String warehouseCode;

    private String warehouseName;

    /** 1普通仓 2中心仓 3前置仓 4退货仓 */
    private Integer warehouseType;

    private Integer priority;

    private Boolean isDefault;
}
