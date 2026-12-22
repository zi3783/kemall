package com.kemall.aftersale.shipment.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 退货包裹商品明细（aftersale_return_shipment_item）。
 *
 * <p>同一售后明细可分多个包裹寄回；跨包裹累计数量 ≤ approved_qty
 * 由应用在 aftersale_item 行锁下校验，DB 无 CHECK（跨行约束）。
 * SKU 通过 aftersale_item_id 关联售后明细获得。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReturnShipmentItem {

    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long aftersaleId;

    private Long returnShipmentId;

    /** 售后商品明细 ID（uk：同包裹同明细唯一） */
    private Long aftersaleItemId;

    /** 本包裹寄回数量 */
    private Long returnQty;

    private LocalDateTime createdAt;
}
