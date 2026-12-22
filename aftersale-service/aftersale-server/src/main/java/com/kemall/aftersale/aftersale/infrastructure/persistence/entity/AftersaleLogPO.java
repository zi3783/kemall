package com.kemall.aftersale.aftersale.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 售后状态变更日志持久化对象（aftersale_log）。
 *
 * <p>表无 updated_at 列，不继承 BasePO；id 与 createdAt 手动填充。</p>
 */
@Data
@TableName("aftersale_log")
public class AftersaleLogPO implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long aftersaleId;

    private Integer fromStatus;

    private Integer toStatus;

    private String operationType;

    /** 1消费者 2商家员工 3平台管理员 4系统 */
    private Integer operatorType;

    private Long operatorId;

    private String remark;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
