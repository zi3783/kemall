package com.kemall.fulfill.fulfillment.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 履约单 PO（fulfillment_order）。无 deleted 列，不启用逻辑删除。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("fulfillment_order")
public class FulfillmentOrderPO extends BasePO {

    private static final long serialVersionUID = 1L;

    private Long tenantId;

    private Long shopId;

    private String fulfillmentNo;

    private Long orderId;

    private String orderNo;

    private Long userId;

    /** 10待履约 20处理中 30部分发货 40全部发货 50部分签收 60已完成 70已取消 */
    private Integer status;

    private Long totalQuantity;

    private Long shippedQuantity;

    private Long receivedQuantity;

    private Long cancelledQuantity;

    private LocalDateTime startedAt;

    private LocalDateTime allShippedAt;

    private LocalDateTime completedAt;

    private LocalDateTime canceledAt;

    private Integer cancelReasonType;

    private String cancelReason;

    private Integer cancelledByType;

    private Long cancelledBy;

    @Version
    private Integer version;

    private String remark;
}
