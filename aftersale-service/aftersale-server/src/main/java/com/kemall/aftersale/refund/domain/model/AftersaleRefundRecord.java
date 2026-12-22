package com.kemall.aftersale.refund.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 售后与 Trade 退款单关联（aftersale_refund_record + aftersale_refund_item）。
 *
 * <p>售后不执行 Pay 退款，退款经 Trade API 创建退款单后记录映射；
 * 状态与 Trade 退款单一致，由退款状态事件驱动推进。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AftersaleRefundRecord {

    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long aftersaleId;

    /** Trade 退款单 ID（跨服务引用，uk） */
    private Long tradeRefundOrderId;

    /** Trade 退款单号（uk） */
    private String refundNo;

    private Long refundAmount;

    private String currency;

    private RefundRecordStatus status;

    private String failureReason;

    private LocalDateTime completedAt;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @Builder.Default
    private List<AftersaleRefundItem> items = new ArrayList<>();
}
