package com.kemall.inventory.reservation.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 预占明细持久化对象（stock_reservation_item）。
 *
 * <p>明细表无 updated_at 列（分配快照不可变），故不继承 BasePO；
 * 手写 id 与 createdAt 字段填充。</p>
 */
@Data
@TableName("stock_reservation_item")
public class StockReservationItemPO implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    private Long tenantId;

    private Long reservationId;

    private String orderLineNo;

    private Long stockId;

    private Long skuId;

    private Long warehouseId;

    /** 实际库存归属店铺（0=租户共享） */
    private Long shopId;

    private Long quantity;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
