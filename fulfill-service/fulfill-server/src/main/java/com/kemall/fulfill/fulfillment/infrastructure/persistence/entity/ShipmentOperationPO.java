package com.kemall.fulfill.fulfillment.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 发货操作幂等记录 PO（shipment_operation）。
 *
 * <p>该表只有 created_at / completed_at（无 updated_at），因此不继承 BasePO。</p>
 */
@Data
@TableName("shipment_operation")
public class ShipmentOperationPO {

    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    private Long tenantId;

    private Long shopId;

    /** 1创建包裹 2确认发货 3取消包裹 4确认签收 */
    private Integer operationType;

    private String idempotencyKey;

    /** 请求参数 SHA-256（64 位 hex） */
    private String requestHash;

    private Long fulfillmentOrderId;

    private Long shipmentId;

    /** 1处理中 2成功 3明确失败 */
    private Integer status;

    private String responseSnapshot;

    private String errorCode;

    private String errorMessage;

    private LocalDateTime createdAt;

    private LocalDateTime completedAt;
}
