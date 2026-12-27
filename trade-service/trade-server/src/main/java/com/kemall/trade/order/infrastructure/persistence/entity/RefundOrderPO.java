package com.kemall.trade.order.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 退款业务单 PO（refund_order）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("refund_order")
public class RefundOrderPO extends BasePO {

    private Long tenantId;

    private Long shopId;

    private Long orderId;

    private Long orderPaymentRecordId;

    private String refundNo;

    private String payRefundNo;

    private Long userId;

    /** 1商品部分退款 2订单全额退款 3订单取消退款 */
    private Integer refundType;

    private Long refundAmount;

    private String currency;

    /** 0申请中 1审核通过 2退款处理中 3退款成功 4退款失败 5已关闭 */
    private Integer status;

    private Integer reasonType;

    private String reason;

    /** 是否跳过库存补偿：0 否 1 是（售后退货退款由验收环节入库） */
    private Integer skipInventoryCompensate;

    /** 受理该退款的订单操作幂等键 */
    private String operationKey;

    private String requestHash;

    private String idempotencyKey;

    private LocalDateTime appliedAt;

    private LocalDateTime completedAt;

    @TableLogic
    private Integer deleted;
}
