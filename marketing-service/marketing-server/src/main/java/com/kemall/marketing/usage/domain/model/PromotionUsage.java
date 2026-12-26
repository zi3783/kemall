package com.kemall.marketing.usage.domain.model;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 营销权益使用记录聚合根（promotion_usage）。
 *
 * <p>一个子订单 × 一类权益 = 一行；平台/租户券跨子订单时多行共享同一 usage_group_no。</p>
 */
@Data
@Builder
public class PromotionUsage {

    private Long id;

    private Long tenantId;

    /** 实际使用权益的店铺ID */
    private Long shopId;

    private String usageGroupNo;

    /** Trade 子订单号 */
    private String orderNo;

    private String orderGroupNo;

    private PromotionType promotionType;

    /** 活动ID 或 用户优惠券ID（多态引用，无外键） */
    private Long promotionId;

    /** 活动规则版本，优惠券为 null */
    private Integer ruleVersion;

    /** 该子订单实际分摊的优惠金额 */
    private long discountAmount;

    private PromotionUsageStatus status;

    private LocalDateTime lockedAt;

    private LocalDateTime confirmedAt;

    private LocalDateTime releasedAt;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    /**
     * 构造一条锁定状态的权益使用记录。
     */
    public static PromotionUsage locked(long id, long tenantId, long shopId, String usageGroupNo,
                                        String orderNo, String orderGroupNo, PromotionType promotionType,
                                        long promotionId, Integer ruleVersion, long discountAmount,
                                        LocalDateTime lockedAt) {
        return PromotionUsage.builder()
                .id(id)
                .tenantId(tenantId)
                .shopId(shopId)
                .usageGroupNo(usageGroupNo)
                .orderNo(orderNo)
                .orderGroupNo(orderGroupNo)
                .promotionType(promotionType)
                .promotionId(promotionId)
                .ruleVersion(ruleVersion)
                .discountAmount(discountAmount)
                .status(PromotionUsageStatus.LOCKED)
                .lockedAt(lockedAt)
                .build();
    }
}
