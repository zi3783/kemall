package com.kemall.trace.order.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 订单支付关联记录 PO（order_payment_record）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("order_payment_record")
public class OrderPaymentRecordPO extends BasePO {

    private Long tenantId;

    private Long shopId;

    private Long orderId;

    private String paymentNo;

    private Integer paymentAttemptNo;

    private Long paymentAmount;

    private Long paidAmount;

    private Long refundedAmount;

    private Long refundingAmount;

    private Integer paymentStatus;

    private LocalDateTime paidAt;

    @TableLogic
    private Integer deleted;
}
