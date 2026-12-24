package com.kemall.marketing.coupon.application.dto;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 优惠券模板详情响应（含适用范围）。
 */
@Data
public class CouponTemplateDetailResp {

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

    private List<CouponScopeResp> scopes;
}
