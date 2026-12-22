package com.kemall.inventory.api.rpc.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 售后退货入库结果（RPC 契约）。
 *
 * <p>{@code operationNo} 为 Inventory 库存操作业务单号（stock_operation.operation_no），
 * 售后侧须留痕（aftersale_inventory_record.inventory_operation_no），
 * 同幂等键重放返回首次结果的单号。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StockAftersaleInboundRpcResult implements Serializable {

    private static final long serialVersionUID = 1L;

    /** Inventory 库存操作业务单号（外部引用，售后侧留痕） */
    private String operationNo;

    /** 实际入库仓库 ID（Provider 定位） */
    private Long warehouseId;

    /** 库存归属店铺：0=租户共享库存，正数为店铺库存 */
    private Long stockOwnerShopId;

    private Long skuId;

    /** 本次入库数量 */
    private Long quantity;

    /** 入库后实物在库数量 */
    private Long onHandQtyAfter;
}
