package com.kemall.inventory.api.dto.warehouse;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 仓库信息。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WarehouseInfo implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long warehouseId;

    private Long tenantId;

    /** 0 表示租户共享仓库 */
    private Long shopId;

    private String warehouseCode;

    private String warehouseName;

    /** 1普通仓 2中心仓 3前置仓 4退货仓 */
    private Integer warehouseType;

    private String addressJson;

    private String contactName;

    private String contactPhone;

    /** 1启用 2停用 */
    private Integer status;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
