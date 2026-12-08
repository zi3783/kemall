package com.kemall.inventory.stock.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 库存持久化对象（inventory_stock）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("inventory_stock")
public class InventoryStockPO extends BasePO {

    private static final long serialVersionUID = 1L;

    private Long tenantId;

    /** 库存归属店铺，0=租户共享库存 */
    private Long shopId;

    private Long skuId;

    private Long warehouseId;

    /** 实物在库数量 */
    private Long onHandQty;

    /** 预占数量 */
    private Long reservedQty;

    /** 安全库存 */
    private Long safetyQty;

    /** 乐观锁版本 */
    private Long version;
}
