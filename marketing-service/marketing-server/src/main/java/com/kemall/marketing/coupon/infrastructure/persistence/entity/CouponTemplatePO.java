package com.kemall.marketing.coupon.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 优惠券模板持久化对象（coupon_template）。无 deleted 列，不启用逻辑删除。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("coupon_template")
public class CouponTemplatePO extends BasePO {

    private static final long serialVersionUID = 1L;

    private Long tenantId;

    /** 0 表示平台/租户券，>0 表示店铺券 */
    private Long shopId;

    private String templateNo;

    private String templateName;

    /** 1直减券 2满减券 3折扣券 */
    private Integer couponType;

    private Long thresholdAmount;

    private Long discountAmount;

    /** 折扣率，万分比 */
    private Integer discountRate;

    /** 最大优惠金额，0 表示不限制 */
    private Long maxDiscountAmount;

    /** 发行总量 */
    private Integer totalCount;

    /** 已成功发放数量 */
    private Integer issuedCount;

    /** 每人限领数量 */
    private Integer perUserLimit;

    private LocalDateTime receiveStartAt;

    private LocalDateTime receiveEndAt;

    /** 1固定有效期 2领取后N天 */
    private Integer validType;

    private LocalDateTime validStartAt;

    private LocalDateTime validEndAt;

    /** 领取后有效天数 */
    private Integer validDays;

    /** 0否 1是 */
    private Integer stackable;

    /** 0草稿 1启用 2暂停 3结束 4取消 */
    private Integer status;

    private String description;
}
