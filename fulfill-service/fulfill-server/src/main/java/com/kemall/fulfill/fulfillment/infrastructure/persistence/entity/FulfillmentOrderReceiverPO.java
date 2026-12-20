package com.kemall.fulfill.fulfillment.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 履约单收货地址快照 PO（fulfillment_order_receiver）。无 deleted 列，不启用逻辑删除。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("fulfillment_order_receiver")
public class FulfillmentOrderReceiverPO extends BasePO {

    private static final long serialVersionUID = 1L;

    private Long tenantId;

    private Long shopId;

    private Long fulfillmentOrderId;

    private Long orderId;

    private String receiverName;

    private String receiverPhone;

    private String country;

    private String state;

    private String city;

    private String district;

    private String address;

    private String postalCode;
}
