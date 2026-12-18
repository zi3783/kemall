package com.kemall.trade.order.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 订单优惠分摊 PO（order_discount）。无 updated_at 列，屏蔽基类填充字段。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("order_discount")
public class OrderDiscountPO extends BasePO {

    /** order_discount 无 updated_at 列，不参与 SQL 映射 */
    @TableField(exist = false)
    @Getter
    @Setter
    private LocalDateTime updatedAt;

    private Long tenantId;

    private Long shopId;

    private Long orderId;

    private Long orderItemId;

    private Integer discountType;

    private Long promotionId;

    private Long couponId;

    private String discountName;

    private Long discountAmount;

    private String allocationJson;

    @TableLogic
    private Integer deleted;
}
