package com.kemall.marketing.coupon.domain.model;

import com.kemall.marketing.activity.domain.model.ScopeType;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 优惠券模板聚合根。
 */
@Data
@Builder
public class CouponTemplate {

    private Long id;

    private Long tenantId;

    /** 0 表示平台/租户券，>0 表示店铺券 */
    private Long shopId;

    private String templateNo;

    private String templateName;

    private CouponType couponType;

    private long thresholdAmount;

    private long discountAmount;

    /** 折扣率，万分比 */
    private int discountRate;

    /** 最大优惠金额，0 表示不限制 */
    private long maxDiscountAmount;

    /** 发行总量 */
    private int totalCount;

    /** 已成功发放数量 */
    private int issuedCount;

    /** 每人限领数量 */
    private int perUserLimit;

    private LocalDateTime receiveStartAt;

    private LocalDateTime receiveEndAt;

    private CouponValidType validType;

    private LocalDateTime validStartAt;

    private LocalDateTime validEndAt;

    /** 领取后有效天数 */
    private Integer validDays;

    private boolean stackable;

    private CouponTemplateStatus status;

    private String description;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    public boolean isDraft() {
        return status == CouponTemplateStatus.DRAFT;
    }

    public boolean isActive() {
        return status == CouponTemplateStatus.ACTIVE;
    }

    public boolean isTerminal() {
        return status == CouponTemplateStatus.ENDED || status == CouponTemplateStatus.CANCELED;
    }
}
