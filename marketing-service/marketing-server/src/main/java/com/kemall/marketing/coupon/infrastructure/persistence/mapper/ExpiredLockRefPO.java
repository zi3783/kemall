package com.kemall.marketing.coupon.infrastructure.persistence.mapper;

import lombok.Data;

/**
 * 锁定过期扫描候选游标项。
 */
@Data
public class ExpiredLockRefPO {

    private Long tenantId;

    private Long couponId;

    private String lockedOrderNo;
}
