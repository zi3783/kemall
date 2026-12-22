package com.kemall.trade.order.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 售后数量预留记录 PO（after_sale_lock）。
 */
@Data
@TableName("after_sale_lock")
public class AfterSaleLockPO {

    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long orderId;

    private String orderNo;

    private Long orderItemId;

    private String aftersaleNo;

    private Long lockedQty;

    /** 1占用 2已释放 */
    private Integer status;

    private String requestHash;

    private LocalDateTime lockedAt;

    private LocalDateTime releasedAt;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
