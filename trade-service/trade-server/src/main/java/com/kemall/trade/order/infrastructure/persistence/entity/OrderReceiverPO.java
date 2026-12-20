package com.kemall.trade.order.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 订单收货地址快照 PO（order_receiver）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("order_receiver")
public class OrderReceiverPO extends BasePO {

    private Long tenantId;

    private Long shopId;

    private Long orderId;

    private String receiverName;

    private String receiverPhone;

    private String country;

    private String state;

    private String city;

    private String district;

    private String address;

    private String postalCode;

    @TableLogic
    private Integer deleted;
}
