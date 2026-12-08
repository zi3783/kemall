package com.kemall.inventory.warehouse.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 店铺仓库绑定持久化对象（shop_warehouse_binding）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("shop_warehouse_binding")
public class ShopWarehouseBindingPO extends BasePO {

    private static final long serialVersionUID = 1L;

    private Long tenantId;

    /** 获得仓库使用权限的店铺 */
    private Long shopId;

    private Long warehouseId;

    /** 0否 1默认仓 */
    private Integer isDefault;

    private Integer priority;

    /** 1启用 2停用 */
    private Integer status;
}
