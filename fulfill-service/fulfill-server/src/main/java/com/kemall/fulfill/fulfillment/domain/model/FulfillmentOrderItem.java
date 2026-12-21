package com.kemall.fulfill.fulfillment.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 履约商品明细（fulfillment_order_item）：交易订单明细在履约侧的不可变快照与履约进度。
 *
 * <p>数量语义：required = 应履约数量，shipped = 已确认交给物流（只增不减），
 * received = 已签收，cancelled = 发货前取消，reserved = 已分配给 20 待发货包裹（未确认发货）。
 * 待发数量 = required - shipped - cancelled；可分配数量 = 待发数量 - reserved。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FulfillmentOrderItem {

    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long fulfillmentOrderId;

    private Long orderId;

    /** Trade 订单商品明细 ID（跨服务外部引用） */
    private Long orderItemId;

    private Long skuId;

    private String spuName;

    private String skuName;

    /** SKU 规格快照（JSON 原文） */
    private String skuSpecJson;

    /** 应履约数量 */
    private Long requiredQuantity;

    /** 已发货数量 */
    private Long shippedQuantity;

    /** 已签收数量 */
    private Long receivedQuantity;

    /** 已取消履约数量 */
    private Long cancelledQuantity;

    /**
     * 已分配给 20 待发货包裹的数量（派生值，不落库：按 shipment_item 汇总）。
     */
    private Long reservedQuantity;

    /**
     * 新建明细：发货/签收/取消计数归零。
     */
    public static FulfillmentOrderItem create(Long id, Long tenantId, Long shopId, Long fulfillmentOrderId,
                                              Long orderId, Long orderItemId, Long skuId, String spuName,
                                              String skuName, String skuSpecJson, Long requiredQuantity) {
        return FulfillmentOrderItem.builder()
                .id(id)
                .tenantId(tenantId)
                .shopId(shopId)
                .fulfillmentOrderId(fulfillmentOrderId)
                .orderId(orderId)
                .orderItemId(orderItemId)
                .skuId(skuId)
                .spuName(spuName)
                .skuName(skuName)
                .skuSpecJson(skuSpecJson)
                .requiredQuantity(requiredQuantity)
                .shippedQuantity(0L)
                .receivedQuantity(0L)
                .cancelledQuantity(0L)
                .build();
    }

    /**
     * 待发货数量 = 应履约 - 已发货 - 已取消（含已分配给待发货包裹但尚未确认发货的数量）。
     */
    public long pendingQuantity() {
        long required = requiredQuantity == null ? 0L : requiredQuantity;
        long shipped = shippedQuantity == null ? 0L : shippedQuantity;
        long cancelled = cancelledQuantity == null ? 0L : cancelledQuantity;
        return required - shipped - cancelled;
    }

    /**
     * 可分配数量 = 待发货数量 - 已分配给 20 待发货包裹的数量。
     */
    public long availableQuantity() {
        long reserved = reservedQuantity == null ? 0L : reservedQuantity;
        return Math.max(0L, pendingQuantity() - reserved);
    }
}
