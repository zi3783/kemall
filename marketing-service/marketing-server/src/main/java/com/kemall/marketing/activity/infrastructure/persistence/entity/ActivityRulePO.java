package com.kemall.marketing.activity.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 活动规则持久化对象（activity_rule）。
 *
 * <p>满减(1)：threshold_amount>=0, discount_amount>0, discount_rate=0；
 * 折扣(2)：discount_rate>0 且 <10000, discount_amount=0。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("activity_rule")
public class ActivityRulePO extends BasePO {

    private static final long serialVersionUID = 1L;

    private Long tenantId;

    private Long shopId;

    private Long activityId;

    private Integer ruleVersion;

    /** 1满减 2折扣 */
    private Integer ruleType;

    private Long thresholdAmount;

    private Long discountAmount;

    /** 折扣率，万分比 */
    private Integer discountRate;

    /** 最大优惠金额，0表示不限制 */
    private Long maxDiscountAmount;

    private Integer priority;
}
