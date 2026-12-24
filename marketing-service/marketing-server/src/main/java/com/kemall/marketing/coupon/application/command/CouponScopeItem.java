package com.kemall.marketing.coupon.application.command;

import com.kemall.marketing.activity.domain.model.IncludeFlag;
import com.kemall.marketing.activity.domain.model.ScopeType;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 适用范围项。
 */
@Data
public class CouponScopeItem {

    @NotNull(message = "范围类型不能为空")
    private ScopeType scopeType;

    /** 目标ID，全部商品时传0 */
    private long targetId;

    @NotNull(message = "包含/排除标记不能为空")
    private IncludeFlag includeFlag;
}
