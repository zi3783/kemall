package com.kemall.inventory.api.rpc.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 单仓库存明细（RPC 契约）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StockDetailRpcInfo implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long stockId;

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

    /** 可用库存（派生：max(onHand - reserved - safety, 0)） */
    private Long availableQty;

    /** 乐观锁版本 */
    private Long version;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
