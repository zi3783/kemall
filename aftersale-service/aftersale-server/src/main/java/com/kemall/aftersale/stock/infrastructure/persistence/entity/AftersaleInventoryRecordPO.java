package com.kemall.aftersale.stock.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 售后库存操作关联持久化对象（aftersale_inventory_record）。无 deleted 列，不启用逻辑删除。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("aftersale_inventory_record")
public class AftersaleInventoryRecordPO extends BasePO {

    private static final long serialVersionUID = 1L;

    private Long tenantId;

    private Long shopId;

    private Long aftersaleId;

    private Long aftersaleItemId;

    private String inventoryOperationNo;

    /** 1退货入库 2其他库存调整 */
    private Integer operationType;

    private Long skuId;

    private Long warehouseId;

    private Long stockOwnerShopId;

    private Long quantity;

    /** 0待处理 1处理中 2成功 3失败 */
    private Integer status;

    private String failureReason;

    private LocalDateTime completedAt;
}
