package com.kemall.marketing.coupon.application.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 可领取优惠券列表项。
 */
@Data
public class AvailableCouponResp {

    private Long templateId;

    private String templateNo;

    private String templateName;

    private Integer couponType;

    private long thresholdAmount;

    private long discountAmount;

    private int discountRate;

    private long maxDiscountAmount;

    private int totalCount;

    private int issuedCount;

    /** 剩余库存 = totalCount - issuedCount */
    private int remainingStock;

    private int perUserLimit;

    private LocalDateTime receiveStartAt;

    private LocalDateTime receiveEndAt;

    private Integer validType;

    private LocalDateTime validStartAt;

    private LocalDateTime validEndAt;

    private Integer validDays;

    private boolean stackable;

    private String description;

    /** 当前用户在该模板下已领取数量 */
    private int receivedCount;

    /** 当前用户剩余可领数量 = perUserLimit - receivedCount（不小于 0） */
    private int remainingQuota;
}
