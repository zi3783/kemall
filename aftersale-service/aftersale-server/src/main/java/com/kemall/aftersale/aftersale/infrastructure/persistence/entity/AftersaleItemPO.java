package com.kemall.aftersale.aftersale.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 售后商品明细持久化对象（aftersale_item）。无 deleted 列，不启用逻辑删除。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("aftersale_item")
public class AftersaleItemPO extends BasePO {

    private static final long serialVersionUID = 1L;

    private Long tenantId;

    private Long shopId;

    private Long aftersaleId;

    /** Trade 原订单商品明细 ID */
    private Long orderItemId;

    private Long skuId;

    private String productName;

    private String skuName;

    private String skuImage;

    private Long unitPrice;

    private Long originalAmount;

    private Long discountAmount;

    private Long payableAmount;

    private Long applyQty;

    private Long approvedQty;

    private Long refundingQty;

    private Long refundedQty;

    private Long applyAmount;

    private Long approvedAmount;

    private Long refundingAmount;

    private Long refundedAmount;
}
