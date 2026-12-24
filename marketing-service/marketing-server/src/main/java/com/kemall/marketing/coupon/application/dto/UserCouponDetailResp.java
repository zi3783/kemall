package com.kemall.marketing.coupon.application.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 我的优惠券详情。
 */
@Data
public class UserCouponDetailResp {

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

    private Integer status;

    private LocalDateTime receivedAt;

    private LocalDateTime validStartAt;

    private LocalDateTime validEndAt;

    private String lockedOrderNo;

    private LocalDateTime lockedAt;

    private LocalDateTime lockExpiredAt;

    private String usedOrderNo;

    private LocalDateTime usedAt;

    private LocalDateTime revokedAt;

    private String revokeReason;
}
