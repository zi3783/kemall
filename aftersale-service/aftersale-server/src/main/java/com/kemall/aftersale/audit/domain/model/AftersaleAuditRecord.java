package com.kemall.aftersale.audit.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 售后审核记录（aftersale_audit_record，多轮审核逐条保留）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AftersaleAuditRecord {

    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long aftersaleId;

    /** 审核轮次（uk：同售后单轮次唯一） */
    private Integer auditRound;

    private AuditResult auditResult;

    /** 本次审核通过金额 */
    private Long approvedAmount;

    /** 审核人类型：1商家员工 2平台管理员 3系统 */
    private Integer auditorType;

    private Long auditorId;

    private String auditRemark;

    private LocalDateTime createdAt;
}
