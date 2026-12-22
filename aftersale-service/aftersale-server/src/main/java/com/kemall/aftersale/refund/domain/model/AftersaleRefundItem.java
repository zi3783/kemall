package com.kemall.aftersale.refund.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 售后退款商品关联明细（aftersale_refund_item）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AftersaleRefundItem {

    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long aftersaleId;

    private Long aftersaleRefundRecordId;

    private Long aftersaleItemId;

    /** Trade 退款商品明细 ID（跨服务引用） */
    private Long tradeRefundOrderItemId;

    private Long refundQty;

    private Long refundAmount;

    private LocalDateTime createdAt;
}
