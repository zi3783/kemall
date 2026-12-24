package com.kemall.marketing.coupon.application.command;

import com.kemall.marketing.coupon.domain.model.CouponType;
import com.kemall.marketing.coupon.domain.model.CouponValidType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 编辑优惠券模板命令（仅 DRAFT 状态可编辑）。
 */
@Data
public class UpdateCouponTemplateCommand implements CouponTemplateFields {

    @NotBlank(message = "优惠券名称不能为空")
    private String templateName;

    @NotNull(message = "优惠券类型不能为空")
    private CouponType couponType;

    private long thresholdAmount;

    private long discountAmount;

    private int discountRate;

    private long maxDiscountAmount;

    @NotNull(message = "发行总量不能为空")
    @Positive(message = "发行总量必须大于0")
    private Integer totalCount;

    @NotNull(message = "每人限领数量不能为空")
    @Positive(message = "每人限领数量必须大于0")
    private Integer perUserLimit;

    @NotNull(message = "领取开始时间不能为空")
    private LocalDateTime receiveStartAt;

    @NotNull(message = "领取结束时间不能为空")
    private LocalDateTime receiveEndAt;

    @NotNull(message = "有效期类型不能为空")
    private CouponValidType validType;

    private LocalDateTime validStartAt;

    private LocalDateTime validEndAt;

    private Integer validDays;

    private boolean stackable;

    private String description;
}
