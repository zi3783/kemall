package com.kemall.fulfill.fulfillment.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 发货单/包裹 PO（shipment）。无 deleted 列，不启用逻辑删除。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("shipment")
public class ShipmentPO extends BasePO {

    private static final long serialVersionUID = 1L;

    private Long tenantId;

    private Long shopId;

    private Long fulfillmentOrderId;

    private String shipmentNo;

    /** 10已创建 20待发货 30已发货 40运输中 50派送中 60已签收 70异常 80已取消 */
    private Integer status;

    private String carrierCode;

    private String carrierName;

    private String trackingNo;

    private String senderName;

    private String senderPhone;

    private String senderAddress;

    private String receiverName;

    private String receiverPhone;

    private String receiverCountry;

    private String receiverState;

    private String receiverCity;

    private String receiverDistrict;

    private String receiverAddress;

    private String receiverPostalCode;

    private LocalDateTime shippedAt;

    private LocalDateTime signedAt;

    private Integer signedSource;

    private Long signedBy;

    private LocalDateTime canceledAt;

    private String remark;

    @Version
    private Integer version;
}
