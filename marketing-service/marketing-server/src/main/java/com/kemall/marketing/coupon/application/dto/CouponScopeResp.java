package com.kemall.marketing.coupon.application.dto;

import lombok.Data;

/**
 * 优惠券适用范围响应。
 */
@Data
public class CouponScopeResp {

    private Long id;

    private Integer scopeType;

    private long targetId;

    private Integer includeFlag;
}
