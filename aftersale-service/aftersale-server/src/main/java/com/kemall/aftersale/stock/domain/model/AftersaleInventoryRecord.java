package com.kemall.aftersale.stock.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 售后库存操作关联记录（aftersale_inventory_record）。
 *
 * <p>inventory_operation_no 为 Inventory 库存操作业务单号（外部引用，uk）；
 * shop_id 是业务店铺，stock_owner_shop_id 跟随 Inventory 库存归属。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AftersaleInventoryRecord {

    private Long id;

    private Long tenantId;

    /** 业务所属店铺 */
    private Long shopId;

    private Long aftersaleId;

    private Long aftersaleItemId;

    /** Inventory 库存操作业务单号（外部引用） */
    private String inventoryOperationNo;

    private InventoryOperationType operationType;

    private Long skuId;

    /** Inventory 仓库 ID（跨服务引用） */
    private Long warehouseId;

    /** 库存归属店铺：0租户共享库存，正数为店铺库存 */
    private Long stockOwnerShopId;

    private Long quantity;

    private InventoryRecordStatus status;

    private String failureReason;

    private LocalDateTime completedAt;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    /**
     * 入库成功回填。
     */
    public void markSuccess(String operationNo, Long warehouseId, Long stockOwnerShopId,
                            LocalDateTime now) {
        this.inventoryOperationNo = operationNo;
        this.warehouseId = warehouseId;
        this.stockOwnerShopId = stockOwnerShopId;
        this.status = InventoryRecordStatus.SUCCESS;
        this.failureReason = null;
        this.completedAt = now;
    }

    /**
     * 入库失败回填（可重试）。
     */
    public void markFailed(String failureReason, LocalDateTime now) {
        this.status = InventoryRecordStatus.FAILED;
        this.failureReason = failureReason;
        this.completedAt = now;
    }
}
