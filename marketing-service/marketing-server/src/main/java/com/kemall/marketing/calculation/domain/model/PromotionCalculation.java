package com.kemall.marketing.calculation.domain.model;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 营销优惠计算快照聚合根（promotion_calculation）。
 *
 * <p>注意：快照仅记录营销侧计算结果，订单最终应付金额与优惠明细仍以 Trade 为准。</p>
 */
@Data
@Builder
public class PromotionCalculation {

    private Long id;

    private Long tenantId;

    private String orderGroupNo;

    private String calculationNo;

    private CalculationStatus status;

    private long originalAmount;

    private long promotionDiscount;

    private long couponDiscount;

    private long totalDiscount;

    private long payableAmount;

    /** 完整计算快照（JSON） */
    private String calculationSnapshot;

    private LocalDateTime expiredAt;

    private LocalDateTime confirmedAt;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    public boolean isTrial() {
        return status == CalculationStatus.PREVIEW;
    }

    /** 试算结果是否已过期。 */
    public boolean isExpiredAt(LocalDateTime now) {
        return expiredAt != null && !expiredAt.isAfter(now);
    }
}
