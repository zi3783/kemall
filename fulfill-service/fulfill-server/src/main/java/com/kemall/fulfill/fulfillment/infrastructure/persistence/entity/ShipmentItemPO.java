package com.kemall.fulfill.fulfillment.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 发货商品明细 PO（shipment_item）。
 *
 * <p>该表只有 created_at（无 updated_at），因此不继承 BasePO，避免自动填充写入不存在的列。</p>
 */
@Data
@TableName("shipment_item")
public class ShipmentItemPO {

    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long fulfillmentOrderId;

    private Long shipmentId;

    private Long fulfillmentOrderItemId;

    private Long orderId;

    private Long orderItemId;

    private Long skuId;

    private String skuName;

    /** 列名 sku_spec（JSON） */
    @TableField("sku_spec")
    private String skuSpecJson;

    private Long quantity;
}
