package com.kemall.aftersale.shipment.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 售后退货包裹持久化对象（aftersale_return_shipment）。无 deleted 列，不启用逻辑删除。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("aftersale_return_shipment")
public class ReturnShipmentPO extends BasePO {

    private static final long serialVersionUID = 1L;

    private Long tenantId;

    private Long shopId;

    private Long aftersaleId;

    private String returnNo;

    private String carrierCode;

    private String carrierName;

    private String trackingNo;

    private String senderName;

    private String senderPhone;

    private String receiverName;

    private String receiverPhone;

    private String receiverAddress;

    /** 10待寄出 20运输中 30已签收 40物流异常 50已取消 */
    private Integer status;

    private LocalDateTime shippedAt;

    private LocalDateTime receivedAt;
}
