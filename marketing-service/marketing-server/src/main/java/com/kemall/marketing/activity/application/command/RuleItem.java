package com.kemall.marketing.activity.application.command;

import com.kemall.marketing.activity.domain.model.RuleType;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 单条规则保存项。
 */
@Data
public class RuleItem {

    private Long ruleId;

    @NotNull(message = "规则类型不能为空")
    private RuleType ruleType;

    /** 满减门槛金额（分），满减券必填；折扣券为 0 */
    private long thresholdAmount;

    /** 优惠金额（分），满减/直减必填；折扣券为 0 */
    private long discountAmount;

    /** 折扣率（万分比），折扣券必填（1000-9999）；满减为 0 */
    private int discountRate;

    /** 最大优惠金额（分），0 表示不限制 */
    private long maxDiscountAmount;

    /** 优先级，越小越优先 */
    private int priority;
}
