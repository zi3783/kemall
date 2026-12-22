package com.kemall.aftersale.refund.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 售后退款商品关联明细持久化对象（aftersale_refund_item）。
 *
 * <p>表无 updated_at 列，不继承 BasePO；id 与 createdAt 手动填充。</p>
 */
@Data
@TableName("aftersale_refund_item")
public class AftersaleRefundItemPO implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long aftersaleId;

    private Long aftersaleRefundRecordId;

    private Long aftersaleItemId;

    private Long tradeRefundOrderItemId;

    private Long refundQty;

    private Long refundAmount;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
