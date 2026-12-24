package com.kemall.marketing.coupon.application.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 优惠券模板列表项响应。
 */
@Data
public class CouponTemplateResp {

    private Long id;

    private String templateNo;

    private String templateName;

    private Integer couponType;

    private long thresholdAmount;

    private long discountAmount;

    private int discountRate;

    private long maxDiscountAmount;

    private int totalCount;

    private int issuedCount;

    private int perUserLimit;

    private LocalDateTime receiveStartAt;

    private LocalDateTime receiveEndAt;

    private Integer validType;

    private LocalDateTime validStartAt;

    private LocalDateTime validEndAt;

    private Integer validDays;

    private boolean stackable;

    private Integer status;

    private String description;

    private LocalDateTime createdAt;
}
