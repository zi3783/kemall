package com.kemall.marketing.coupon.infrastructure.persistence.mapper;

import lombok.Data;

/**
 * 过期扫描候选游标项。
 */
@Data
public class ExpiredCouponRefPO {

    private Long tenantId;

    private Long couponId;
}
