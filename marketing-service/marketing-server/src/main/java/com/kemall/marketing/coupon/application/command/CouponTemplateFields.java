package com.kemall.marketing.coupon.application.command;

import com.kemall.marketing.coupon.domain.model.CouponType;
import com.kemall.marketing.coupon.domain.model.CouponValidType;

import java.time.LocalDateTime;

/**
 * 优惠券模板字段公共契约（Create/Update 命令共用，用于校验）。
 */
public interface CouponTemplateFields {

    String getTemplateName();

    CouponType getCouponType();

    long getThresholdAmount();

    long getDiscountAmount();

    int getDiscountRate();

    long getMaxDiscountAmount();

    Integer getTotalCount();

    Integer getPerUserLimit();

    LocalDateTime getReceiveStartAt();

    LocalDateTime getReceiveEndAt();

    CouponValidType getValidType();

    LocalDateTime getValidStartAt();

    LocalDateTime getValidEndAt();

    Integer getValidDays();

    boolean isStackable();

    String getDescription();
}
