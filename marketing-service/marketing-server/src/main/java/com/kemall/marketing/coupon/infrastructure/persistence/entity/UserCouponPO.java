package com.kemall.marketing.coupon.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 用户优惠券持久化对象（user_coupon）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("user_coupon")
public class UserCouponPO extends BasePO {

    private static final long serialVersionUID = 1L;

    private Long tenantId;

    private Long shopId;

    private Long templateId;

    private Long userId;

    private String couponCode;

    private Integer receiveType;

    private String sourceNo;

    private String receiveRequestId;

    /** 0未使用 1已锁定 2已使用 3已过期 4已撤销 */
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
