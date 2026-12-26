package com.kemall.marketing.usage.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 营销权益使用记录持久化对象（promotion_usage）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("promotion_usage")
public class PromotionUsagePO extends BasePO {

    private static final long serialVersionUID = 1L;

    private Long tenantId;

    private Long shopId;

    private String usageGroupNo;

    private String orderNo;

    private String orderGroupNo;

    /** 1营销活动 2优惠券 */
    private Integer promotionType;

    private Long promotionId;

    private Integer ruleVersion;

    private Long discountAmount;

    /** 1锁定 2确认使用 3释放 */
    private Integer status;

    private LocalDateTime lockedAt;

    private LocalDateTime confirmedAt;

    private LocalDateTime releasedAt;
}
