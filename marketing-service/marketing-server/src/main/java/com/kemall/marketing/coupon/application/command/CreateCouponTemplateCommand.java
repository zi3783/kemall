package com.kemall.marketing.coupon.application.command;

import com.kemall.marketing.coupon.domain.model.CouponType;
import com.kemall.marketing.coupon.domain.model.CouponValidType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 创建优惠券模板命令（DRAFT）。
 */
@Data
public class CreateCouponTemplateCommand implements CouponTemplateFields {

    @NotBlank(message = "优惠券名称不能为空")
    private String templateName;

    @NotNull(message = "优惠券类型不能为空")
    private CouponType couponType;

    /** 使用门槛（分），直减券/折扣券为0 */
    private long thresholdAmount;

    /** 优惠金额（分），折扣券为0 */
    private long discountAmount;

    /** 折扣率（万分比），直减券/满减券为0 */
    private int discountRate;

    /** 最大优惠金额（分），0 表示不限制 */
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

    /** 固定有效期开始时间（validType=1 时必填） */
    private LocalDateTime validStartAt;

    /** 固定有效期结束时间（validType=1 时必填） */
    private LocalDateTime validEndAt;

    /** 领取后有效天数（validType=2 时必填） */
    private Integer validDays;

    /** 是否允许叠加其他优惠 */
    private boolean stackable;

    private String description;
}
