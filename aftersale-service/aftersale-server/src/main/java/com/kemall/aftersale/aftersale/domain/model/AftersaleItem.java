package com.kemall.aftersale.aftersale.domain.model;

import com.kemall.aftersale.aftersale.domain.exception.AftersaleBusinessException;
import com.kemall.aftersale.aftersale.domain.exception.AftersaleErrorCode;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 售后商品明细（aftersale_item，聚合内实体）。
 *
 * <p>商品/SKU/价格/优惠均为 Trade 订单明细快照，申请后不再查询现价。
 * 数量四段（apply/approved/refunding/refunded）与金额四段由应用在行锁下推进，
 * 守恒由 DB CHECK 约束兜底：approved ≤ apply，refunding + refunded ≤ approved。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AftersaleItem {

    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long aftersaleId;

    /** Trade 原订单商品明细 ID */
    private Long orderItemId;

    private Long skuId;

    /** 商品名称快照 */
    private String productName;

    private String skuName;

    private String skuImage;

    /** 原订单成交单价快照 */
    private Long unitPrice;

    /** 原商品金额快照 */
    private Long originalAmount;

    /** 优惠分摊金额快照 */
    private Long discountAmount;

    /** 商品实付金额快照 */
    private Long payableAmount;

    /** 申请售后数量 */
    private Long applyQty;

    private Long approvedQty;

    private Long refundingQty;

    private Long refundedQty;

    private Long applyAmount;

    private Long approvedAmount;

    private Long refundingAmount;

    private Long refundedAmount;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    /**
     * 审核通过：累加通过数量与金额（上限 = 申请值）。
     */
    public void approve(long qty, long amount) {
        if (qty <= 0 || amount < 0 || this.approvedQty + qty > this.applyQty
                || this.approvedAmount + amount > this.applyAmount) {
            throw new AftersaleBusinessException(AftersaleErrorCode.AUDIT_AMOUNT_INVALID);
        }
        this.approvedQty += qty;
        this.approvedAmount += amount;
    }

    /**
     * 退款编排发起：申请数量转入退款处理中（上限 = 已通过 - 已在途/已退）。
     */
    public void startRefunding(long qty, long amount) {
        if (qty <= 0 || amount < 0
                || this.refundingQty + qty > this.approvedQty - this.refundedQty
                || this.refundingAmount + amount > this.approvedAmount - this.refundedAmount) {
            throw new AftersaleBusinessException(AftersaleErrorCode.REFUND_STATUS_INVALID);
        }
        this.refundingQty += qty;
        this.refundingAmount += amount;
    }

    /**
     * 退款成功：处理中转入已退（数量从 refunding 移入 refunded）。
     */
    public void markRefunded(long qty, long amount) {
        if (qty <= 0 || amount < 0 || this.refundingQty < qty || this.refundingAmount < amount) {
            throw new AftersaleBusinessException(AftersaleErrorCode.REFUND_STATUS_INVALID);
        }
        this.refundingQty -= qty;
        this.refundingAmount -= amount;
        this.refundedQty += qty;
        this.refundedAmount += amount;
    }

    /**
     * 退款失败：处理中回滚（未产生退款）。
     */
    public void rollbackRefunding(long qty, long amount) {
        if (this.refundingQty < qty || this.refundingAmount < amount) {
            throw new AftersaleBusinessException(AftersaleErrorCode.REFUND_STATUS_INVALID);
        }
        this.refundingQty -= qty;
        this.refundingAmount -= amount;
    }
}
