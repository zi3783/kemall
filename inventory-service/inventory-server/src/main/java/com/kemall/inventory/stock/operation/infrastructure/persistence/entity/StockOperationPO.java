package com.kemall.inventory.stock.operation.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 库存操作持久化对象（stock_operation）。
 *
 * <p>操作表无 updated_at 列（V1 仅存成功操作，不更新），故不继承 BasePO；
 * 手写 id 与 createdAt 字段填充，completedAt 由应用显式设置。</p>
 */
@Data
@TableName("stock_operation")
public class StockOperationPO implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    private Long tenantId;

    /** 发起操作的店铺（>0） */
    private Long shopId;

    private String operationNo;

    private String idempotencyKey;

    private String operationType;

    private String bizType;

    private String bizNo;

    private String requestHash;

    /** 2=成功 */
    private Integer status;

    /** 成功结果快照（JSON） */
    private String resultJson;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    private LocalDateTime completedAt;
}
