package com.kemall.aftersale.inspection.domain.model;

import com.kemall.aftersale.aftersale.domain.exception.AftersaleBusinessException;
import com.kemall.aftersale.aftersale.domain.exception.AftersaleErrorCode;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 验收商品明细（aftersale_inspection_item）。
 *
 * <p>V1 强制验收：仅 accepted_qty 触发库存入库；received = accepted + rejected
 * 由 DB CHECK 约束兜底。验收通过数量上限 = 该明细累计寄回数量（应用层校验）。
 * SKU 通过 aftersale_item_id 关联售后明细获得。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AftersaleInspectionItem {

    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long aftersaleId;

    private Long inspectionId;

    /** 售后商品明细 ID（uk：同验收单同明细唯一） */
    private Long aftersaleItemId;

    /** 实际收到数量 */
    private Long receivedQty;

    /** 验收通过数量（触发入库与退款） */
    private Long acceptedQty;

    /** 验收不通过数量（不入库、不退款） */
    private Long rejectedQty;

    private String rejectReasonCode;

    private String rejectReason;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    /**
     * 登记验收结果：received = accepted + rejected（应用校验 + DB CHECK 双保险）。
     */
    public void fillResult(long receivedQty, long acceptedQty, long rejectedQty,
                           String rejectReasonCode, String rejectReason) {
        if (receivedQty < 0 || acceptedQty < 0 || rejectedQty < 0
                || acceptedQty + rejectedQty != receivedQty) {
            throw new AftersaleBusinessException(AftersaleErrorCode.INSPECTION_QTY_INVALID);
        }
        this.receivedQty = receivedQty;
        this.acceptedQty = acceptedQty;
        this.rejectedQty = rejectedQty;
        this.rejectReasonCode = rejectReasonCode;
        this.rejectReason = rejectReason;
    }
}
