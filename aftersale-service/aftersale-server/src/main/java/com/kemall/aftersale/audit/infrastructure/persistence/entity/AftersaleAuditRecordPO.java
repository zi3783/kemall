package com.kemall.aftersale.audit.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 售后审核记录持久化对象（aftersale_audit_record）。无 deleted 列，不启用逻辑删除。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("aftersale_audit_record")
public class AftersaleAuditRecordPO extends BasePO {

    private static final long serialVersionUID = 1L;

    private Long tenantId;

    private Long shopId;

    private Long aftersaleId;

    private Integer auditRound;

    /** 1通过 2拒绝 3要求补充材料 */
    private Integer auditResult;

    private Long approvedAmount;

    /** 1商家员工 2平台管理员 3系统 */
    private Integer auditorType;

    private Long auditorId;

    private String auditRemark;
}
