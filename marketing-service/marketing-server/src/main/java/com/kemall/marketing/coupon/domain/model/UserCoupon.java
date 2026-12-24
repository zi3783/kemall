package com.kemall.marketing.coupon.domain.model;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户优惠券聚合根（user_coupon）。
 *
 * <p>状态机：0未使用 → 1已锁定 → 2已使用；0/1 可 → 3已过期 / 4已撤销。
 * DDL 强约束：仅 status=1 时可存在锁定字段；status=2 时须有核销字段；status=4 时须有撤销时间。</p>
 */
@Data
@Builder
public class UserCoupon {

    private Long id;

    private Long tenantId;

    /** 优惠券归属店铺，与模板 shop_id 一致；0 表示租户级券 */
    private Long shopId;

    private Long templateId;

    /** 持有用户（sys_user.id） */
    private Long userId;

    private String couponCode;

    private ReceiveType receiveType;

    /** 发放来源业务编号 */
    private String sourceNo;

    /** 领取请求幂等 ID */
    private String receiveRequestId;

    private UserCouponStatus status;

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

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    public boolean isUnused() {
        return status == UserCouponStatus.UNUSED;
    }

    public boolean isLocked() {
        return status == UserCouponStatus.LOCKED;
    }

    public boolean isTerminal() {
        return status != null && status.isTerminal();
    }

    /** 是否在可撤销区间（未使用或已锁定）。 */
    public boolean isRevocable() {
        return status == UserCouponStatus.UNUSED || status == UserCouponStatus.LOCKED;
    }

    /** 是否已过有效期。 */
    public boolean isExpiredAt(LocalDateTime now) {
        return validEndAt != null && !validEndAt.isAfter(now);
    }

    /**
     * 构造一张新领取的用户优惠券。
     */
    public static UserCoupon received(long id, long tenantId, long shopId, long templateId, long userId,
                                      String couponCode, String receiveRequestId,
                                      LocalDateTime receivedAt, LocalDateTime validStartAt, LocalDateTime validEndAt) {
        return UserCoupon.builder()
                .id(id)
                .tenantId(tenantId)
                .shopId(shopId)
                .templateId(templateId)
                .userId(userId)
                .couponCode(couponCode)
                .receiveType(ReceiveType.USER_CLAIM)
                .receiveRequestId(receiveRequestId)
                .status(UserCouponStatus.UNUSED)
                .receivedAt(receivedAt)
                .validStartAt(validStartAt)
                .validEndAt(validEndAt)
                .build();
    }
}
