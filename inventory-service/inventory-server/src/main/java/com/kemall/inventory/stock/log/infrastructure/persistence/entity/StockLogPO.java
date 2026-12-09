package com.kemall.inventory.stock.log.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 库存流水持久化对象（stock_log）。
 *
 * <p>流水表无 updated_at 列（append-only），故不继承 BasePO；
 * 手写 id 与 createdAt 字段填充。</p>
 */
@Data
@TableName("stock_log")
public class StockLogPO implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    private Long tenantId;

    /** 发起业务的店铺（>0） */
    private Long shopId;

    /** 实际库存归属店铺（0=租户共享） */
    private Long stockShopId;

    private Long operationId;

    private String operationNo;

    private Long skuId;

    private Long warehouseId;

    private String bizType;

    private String bizNo;

    private String operationType;

    private Long changeOnHand;

    private Long changeReserved;

    private Long beforeOnHand;

    private Long afterOnHand;

    private Long beforeReserved;

    private Long afterReserved;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
