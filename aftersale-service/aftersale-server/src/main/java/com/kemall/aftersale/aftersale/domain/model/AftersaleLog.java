package com.kemall.aftersale.aftersale.domain.model;

import com.kemall.aftersale.operation.domain.model.OperatorType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 售后状态变更日志（aftersale_log）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AftersaleLog {

    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long aftersaleId;

    /** 迁移前状态（可空，初始申请无前态） */
    private Integer fromStatus;

    private Integer toStatus;

    /** 操作类型（与 operation_type 同词汇：APPLY/AUDIT/CANCEL/...） */
    private String operationType;

    private OperatorType operatorType;

    private Long operatorId;

    private String remark;

    private LocalDateTime createdAt;

    /**
     * 记录一次状态迁移。
     */
    public static AftersaleLog of(Long id, Long tenantId, Long shopId, Long aftersaleId,
                                  Integer fromStatus, Integer toStatus, String operationType,
                                  OperatorType operatorType, Long operatorId, String remark,
                                  LocalDateTime now) {
        return AftersaleLog.builder()
                .id(id)
                .tenantId(tenantId)
                .shopId(shopId)
                .aftersaleId(aftersaleId)
                .fromStatus(fromStatus)
                .toStatus(toStatus)
                .operationType(operationType)
                .operatorType(operatorType)
                .operatorId(operatorId)
                .remark(remark)
                .createdAt(now)
                .build();
    }
}
