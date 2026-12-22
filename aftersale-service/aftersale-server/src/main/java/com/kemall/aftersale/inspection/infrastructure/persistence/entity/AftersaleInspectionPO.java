package com.kemall.aftersale.inspection.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 退货验收记录持久化对象（aftersale_inspection）。无 deleted 列，不启用逻辑删除。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("aftersale_inspection")
public class AftersaleInspectionPO extends BasePO {

    private static final long serialVersionUID = 1L;

    private Long tenantId;

    private Long shopId;

    private Long aftersaleId;

    private Long returnShipmentId;

    private Integer inspectionRound;

    /** 10验收中 20全部通过 30部分通过 40全部不通过 */
    private Integer status;

    private Long inspectorId;

    /** 1商家员工 2平台人员 3系统 */
    private Integer inspectorType;

    private String remark;

    private LocalDateTime inspectedAt;
}
