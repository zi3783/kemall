package com.kemall.marketing.coupon.application.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 我的优惠券列表项。
 */
@Data
public class UserCouponResp {

    private Long couponId;

    private String couponCode;

    private Long templateId;

    private String templateNo;

    private String templateName;

    private Integer couponType;

    private long thresholdAmount;

    private long discountAmount;

    private int discountRate;

    private long maxDiscountAmount;

    /** 0未使用 1已锁定 2已使用 3已过期 4已撤销 */
    private Integer status;

    private LocalDateTime receivedAt;

    private LocalDateTime validStartAt;

    private LocalDateTime validEndAt;
}
