package com.kemall.inventory.api.dto.reservation;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 预占分配明细信息（一订单行 × 一仓库 × 一 SKU 的实际分配量）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReservationItemInfo implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private String orderLineNo;

    /** 库存行主键 */
    private Long stockId;

    private Long skuId;

    private Long warehouseId;

    /** 实际库存归属店铺，0=租户共享库存 */
    private Long shopId;

    private Long quantity;

    private LocalDateTime createdAt;
}
