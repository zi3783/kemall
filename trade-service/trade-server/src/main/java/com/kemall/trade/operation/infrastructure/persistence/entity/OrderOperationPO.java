package com.kemall.trace.operation.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 订单业务操作及幂等记录 PO（order_operation）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("order_operation")
public class OrderOperationPO extends BasePO {

    private Long tenantId;

    private Long shopId;

    private Long orderId;

    private Long orderGroupId;

    private String operationNo;

    private Integer operationType;

    private Integer operationStatus;

    private Integer triggerType;

    private String idempotencyKey;

    private String requestHash;

    private Long parentOperationId;

    private Integer operatorType;

    private Long operatorId;

    private String resultCode;

    private String resultMessage;

    private LocalDateTime startedAt;

    private LocalDateTime completedAt;

    @TableLogic
    private Integer deleted;
}
