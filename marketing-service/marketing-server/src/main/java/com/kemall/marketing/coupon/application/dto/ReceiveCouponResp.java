package com.kemall.marketing.coupon.application.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 领取优惠券结果。
 */
@Data
public class ReceiveCouponResp {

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
}
