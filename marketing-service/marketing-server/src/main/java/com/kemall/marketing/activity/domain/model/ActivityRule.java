package com.kemall.marketing.activity.domain.model;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 活动规则。
 *
 * <p>满减(THRESHOLD_REDUCTION)：thresholdAmount>=0, discountAmount>0, discountRate=0；
 * 折扣(DISCOUNT)：discountRate>0 且 <10000, discountAmount=0。</p>
 */
@Data
@Builder
public class ActivityRule {

    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long activityId;

    private int ruleVersion;

    private RuleType ruleType;

    private long thresholdAmount;

    private long discountAmount;

    /** 折扣率，万分比 */
    private int discountRate;

    /** 最大优惠金额，0表示不限制 */
    private long maxDiscountAmount;

    private int priority;

    private LocalDateTime createdAt;
}
