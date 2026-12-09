package com.kemall.inventory.api.rpc.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * SKU 跨仓库存汇总（RPC 契约）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StockSummaryRpcInfo implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long skuId;

    /** 实物在库合计 */
    private Long onHandQty;

    /** 预占合计 */
    private Long reservedQty;

    /** 安全库存合计 */
    private Long safetyQty;

    /** 可用库存合计（派生） */
    private Long availableQty;

    /** 覆盖仓库数 */
    private Integer warehouseCount;
}
