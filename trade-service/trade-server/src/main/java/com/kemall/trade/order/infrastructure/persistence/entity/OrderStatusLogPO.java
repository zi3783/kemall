package com.kemall.trade.order.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 订单状态日志 PO（order_status_log，append-only）。
 * 无 updated_at、无 deleted、无 version。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("order_status_log")
public class OrderStatusLogPO extends BasePO {

    private Long tenantId;

    private Long shopId;

    private Integer aggregateType;

    private Long orderId;

    private Long orderGroupId;

    private Integer fromStatus;

    private Integer toStatus;

    private Long operationId;

    private Integer reasonType;

    private String reason;

    private Integer operatorType;

    private Long operatorId;

    /** order_status_log 无 updated_at 列，不参与 SQL 映射 */
    @TableField(exist = false)
    @Getter
    @Setter
    private LocalDateTime updatedAt;
}
