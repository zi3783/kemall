package com.kemall.account.account.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 手工资金调整单持久化对象（account_adjustment）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("account_adjustment")
public class AccountAdjustmentPO extends BasePO {

    private static final long serialVersionUID = 1L;

    private Long tenantId;

    private Long shopId;

    private Long accountId;

    private String adjustmentNo;

    /** 1调增 2调减 */
    private Integer adjustmentType;

    private Long amount;

    private String reasonCode;

    private String reasonDesc;

    /** 0待审批 1已通过 2已拒绝 3已执行 4已取消 */
    private Integer status;

    private Long applicantId;

    private Long approverId;

    private String approvalRemark;

    private Long transactionId;

    private LocalDateTime appliedAt;

    private LocalDateTime approvedAt;

    private LocalDateTime executedAt;
}
