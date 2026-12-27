package com.kemall.trade.order.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 店铺子订单 PO（trade_order）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("trade_order")
public class TradeOrderPO extends BasePO {

    private Long tenantId;

    private Long shopId;

    private Long userId;

    /** NULL 表示独立订单 */
    private Long orderGroupId;

    private String orderNo;

    private String currency;

    private Integer status;

    private Integer payStatus;

    private Integer fulfillmentStatus;

    private Integer cancelStatus;

    private Long totalAmount;

    private Long discountAmount;

    private Long payableAmount;

    private Long paidAmount;

    private Long refundedAmount;

    private Long refundingAmount;

    private Integer cancelReasonType;

    private String cancelReason;

    private Integer cancelRequestedByType;

    private Long cancelRequestedBy;

    private LocalDateTime cancelRequestedAt;

    private LocalDateTime cancelCompletedAt;

    private LocalDateTime paymentDeadline;

    private String timeoutEventId;

    private Integer timeoutMessageStatus;

    private Long reservationId;

    private Integer reservationStatus;

    private LocalDateTime deductedAt;

    /** 营销结算试算批次号（Marketing 服务引用） */
    private String marketingCalculationNo;

    /** 订单来源：1 普通下单 2 秒杀下单 */
    private Integer orderSource;

    /** 秒杀请求号 */
    private String seckillRequestNo;

    /** 秒杀活动 ID */
    private Long seckillActivityId;

    /** 秒杀商品 ID */
    private Long seckillSkuId;

    @Version
    private Integer version;

    @TableLogic
    private Integer deleted;
}
