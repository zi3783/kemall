package com.kemall.inventory.warehouse.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 仓库持久化对象（warehouse）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("warehouse")
public class WarehousePO extends BasePO {

    private static final long serialVersionUID = 1L;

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
}
