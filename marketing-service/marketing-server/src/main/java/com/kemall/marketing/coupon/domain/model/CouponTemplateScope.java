package com.kemall.marketing.coupon.domain.model;

import com.kemall.marketing.activity.domain.model.IncludeFlag;
import com.kemall.marketing.activity.domain.model.ScopeType;
import lombok.Builder;
import lombok.Data;

/**
 * 优惠券适用范围（值对象）。
 */
@Data
@Builder
public class CouponTemplateScope {

    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long templateId;

    private ScopeType scopeType;

    /** 目标ID，全部商品时为0 */
    private long targetId;

    private IncludeFlag includeFlag;
}
