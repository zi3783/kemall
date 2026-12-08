package com.kemall.inventory.stock.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 库存聚合根：SKU × 仓库 维度的库存量。
 *
 * <p>归属约定：{@code shopId=0} 为租户共享库存，{@code shopId>0} 为店铺私有库存；
 * 归属必须与仓库一致（DB 复合外键兜底，应用层提前校验）。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InventoryStock {

    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long skuId;

    private Long warehouseId;

    private Long onHandQty;

    private Long reservedQty;

    private Long safetyQty;

    /** 乐观锁版本 */
    private Long version;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    /**
     * 数量值对象视图。
     */
    public StockQty qty() {
        return new StockQty(
                onHandQty == null ? 0 : onHandQty,
                reservedQty == null ? 0 : reservedQty,
                safetyQty == null ? 0 : safetyQty);
    }

    /**
     * 可用库存（派生，不落库）。
     */
    public long available() {
        return qty().available();
    }
}
