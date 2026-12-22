package com.kemall.account.account.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 不可变账本持久化对象（account_ledger）。表无 updated_at 列，不继承 BasePO。
 */
@Data
@TableName("account_ledger")
public class AccountLedgerPO implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long accountId;

    private Long transactionId;

    private String transactionNo;

    private Integer sequenceNo;

    private Integer transactionType;

    private Long availableDelta;

    private Long frozenDelta;

    private Long totalDelta;

    private Long availableBalance;

    private Long frozenBalance;

    private Long totalBalance;

    private String currency;

    private String businessType;

    private String businessNo;

    private String remark;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
