package com.kemall.trade.ordergroup.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 订单组 PO（trade_order_group）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("trade_order_group")
public class TradeOrderGroupPO extends BasePO {

    private Long tenantId;

    private Long userId;

    private String groupNo;

    private String currency;

    private Integer status;

    private Integer payStatus;

    private Integer orderCount;

    private Long totalAmount;

    private Long discountAmount;

    private Long payableAmount;

    private Long paidAmount;

    private Long refundedAmount;

    private Long refundingAmount;

    private Integer cancelStatus;

    private Integer cancelReasonType;

    private String cancelReason;

    private Integer cancelRequestedByType;

    private Long cancelRequestedBy;

    private LocalDateTime cancelRequestedAt;

    private LocalDateTime cancelCompletedAt;

    @Version
    private Integer version;

    @TableLogic
    private Integer deleted;
}
