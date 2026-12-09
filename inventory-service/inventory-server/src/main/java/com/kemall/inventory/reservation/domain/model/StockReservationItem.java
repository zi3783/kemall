package com.kemall.inventory.reservation.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 预占分配明细实体：一单行 × 一仓库 × 一 SKU 的实际分配量。
 *
 * <p>这是扣减 / 释放 / 过期的原始分配快照（不变量 #8）：
 * 完成预占后不再重查当前绑定与库存归属，一律按本明细执行。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StockReservationItem {

    private Long id;

    private Long tenantId;

    private Long reservationId;

    private String orderLineNo;

    /** 库存行主键（inventory_stock.id） */
    private Long stockId;

    private Long skuId;

    private Long warehouseId;

    /** 实际库存归属店铺（0=租户共享），与库存行归属一致 */
    private Long shopId;

    private Long quantity;

    private LocalDateTime createdAt;
}
