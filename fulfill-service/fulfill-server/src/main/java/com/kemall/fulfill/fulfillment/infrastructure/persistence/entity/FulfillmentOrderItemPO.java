package com.kemall.fulfill.fulfillment.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 履约商品明细 PO（fulfillment_order_item）。无 deleted 列，不启用逻辑删除。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("fulfillment_order_item")
public class FulfillmentOrderItemPO extends BasePO {

    private static final long serialVersionUID = 1L;

    private Long tenantId;

    private Long shopId;

    private Long fulfillmentOrderId;

    private Long orderId;

    private Long orderItemId;

    private Long skuId;

    private String spuName;

    private String skuName;

    /** 列名 sku_spec（JSON） */
    @TableField("sku_spec")
    private String skuSpecJson;

    private Long requiredQuantity;

    private Long shippedQuantity;

    private Long receivedQuantity;

    private Long cancelledQuantity;
}
