package com.kemall.account.account.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 手工资金调整单（account_adjustment）。
 *
 * <p>审批流：待审批 → 通过/拒绝/取消；通过 → 执行（产生资金交易并回填 transaction_id）。
 * 申请人与审批人必须不同（DB CHECK + 应用校验）。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AccountAdjustment {

    private Long id;

    private long tenantId;

    private long shopId;

    private long accountId;

    private String adjustmentNo;

    private AdjustmentType adjustmentType;

    /** 调整金额（最小货币单位，恒 &gt; 0） */
    private long amount;

    private String reasonCode;

    private String reasonDesc;

    private AdjustmentStatus status;

    private long applicantId;

    private Long approverId;

    private String approvalRemark;

    private Long transactionId;

    private LocalDateTime appliedAt;

    private LocalDateTime approvedAt;

    private LocalDateTime executedAt;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
