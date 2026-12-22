package com.kemall.aftersale.inspection.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 验收商品明细持久化对象（aftersale_inspection_item）。无 deleted 列，不启用逻辑删除。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("aftersale_inspection_item")
public class AftersaleInspectionItemPO extends BasePO {

    private static final long serialVersionUID = 1L;

    private Long tenantId;

    private Long shopId;

    private Long aftersaleId;

    private Long inspectionId;

    private Long aftersaleItemId;

    private Long receivedQty;

    private Long acceptedQty;

    private Long rejectedQty;

    private String rejectReasonCode;

    private String rejectReason;
}
