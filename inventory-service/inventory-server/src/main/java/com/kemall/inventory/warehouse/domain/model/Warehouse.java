package com.kemall.inventory.warehouse.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 仓库聚合根。
 *
 * <p>归属约定：{@code shopId=0} 为租户共享仓库，{@code shopId>0} 为店铺私有仓库。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Warehouse {

    private Long id;

    private Long tenantId;

    private Long shopId;

    private String warehouseCode;

    private String warehouseName;

    private WarehouseType warehouseType;

    private String addressJson;

    private String contactName;

    private String contactPhone;

    private WarehouseStatus status;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    /**
     * 是否为租户共享仓库。
     */
    public boolean isTenantShared() {
        return shopId != null && shopId == 0L;
    }

    /**
     * 是否归属于指定店铺。
     */
    public boolean ownedBy(long targetShopId) {
        return shopId != null && shopId == targetShopId;
    }

    public void enable() {
        this.status = WarehouseStatus.ENABLED;
    }

    public void disable() {
        this.status = WarehouseStatus.DISABLED;
    }

    /**
     * 编辑仓库基础信息（编码不可变更）。
     */
    public void updateProfile(String warehouseName,
                              WarehouseType warehouseType,
                              String addressJson,
                              String contactName,
                              String contactPhone) {
        this.warehouseName = warehouseName;
        this.warehouseType = warehouseType;
        this.addressJson = addressJson;
        this.contactName = contactName;
        this.contactPhone = contactPhone;
    }
}
