package com.kemall.trade.api.rpc.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 订单售后快照：明细数量口径 quantity = refunded + refunding + afterSaleLocked + 可售后余量。
 */
@Data
public class AfterSaleSnapshotRpc implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long tenantId;

    private Long shopId;

    private Long orderId;

    private String orderNo;

    /** 消费者用户 ID */
    private Long userId;

    /** 币种 */
    private String currency;

    /** 订单状态（10待支付 30已支付 40履约中 50已完成 等） */
    private Integer orderStatus;

    /** 支付状态（2 已支付可售后） */
    private Integer payStatus;

    /** 订单实付金额（分） */
    private Long payableAmount;

    /** 订单已退金额（分） */
    private Long refundedAmount;

    /** 订单退款处理中金额（分） */
    private Long refundingAmount;

    /** 订单商品明细 */
    private List<AfterSaleSnapshotItemRpc> items;
}
