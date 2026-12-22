package com.kemall.aftersale.inspection.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 退货验收记录（aftersale_inspection，一个包裹一轮验收，重新验收开新一轮）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AftersaleInspection {

    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long aftersaleId;

    /** 退货包裹 ID（uk：同包裹轮次唯一） */
    private Long returnShipmentId;

    private Integer inspectionRound;

    private InspectionStatus status;

    private Long inspectorId;

    /** 1商家员工 2平台人员 3系统 */
    private Integer inspectorType;

    private String remark;

    private LocalDateTime inspectedAt;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @Builder.Default
    private List<AftersaleInspectionItem> items = new ArrayList<>();

    /**
     * 登记验收结果：按明细 received = accepted + rejected 汇总定轮次状态。
     */
    public void fillResult(LocalDateTime now) {
        long accepted = items.stream().mapToLong(i -> nz(i.getAcceptedQty())).sum();
        long rejected = items.stream().mapToLong(i -> nz(i.getRejectedQty())).sum();
        if (rejected == 0) {
            this.status = InspectionStatus.ALL_ACCEPTED;
        } else if (accepted == 0) {
            this.status = InspectionStatus.ALL_REJECTED;
        } else {
            this.status = InspectionStatus.PARTIAL_ACCEPTED;
        }
        this.inspectedAt = now;
    }

    private static long nz(Long value) {
        return value == null ? 0L : value;
    }
}
