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
 * 资金交易持久化对象（account_transaction）。表无 updated_at 列，不继承 BasePO。
 */
@Data
@TableName("account_transaction")
public class AccountTransactionPO implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long accountId;

    private String transactionNo;

    /** 1入金 2出金 3冻结 4核销 5解冻 6退款 7调整 */
    private Integer transactionType;

    /** 发生额（最小货币单位，恒 > 0） */
    private Long amount;

    private String currency;

    private String businessType;

    private String businessNo;

    private String businessEventNo;

    private Long businessRefId;

    private Long relatedTransactionId;

    /** 1成功 2失败 */
    private Integer status;

    private String remark;

    private LocalDateTime occurredAt;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
