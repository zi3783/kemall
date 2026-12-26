package com.kemall.marketing.outbox.domain.model;

/**
 * 营销域事件类型常量。
 */
public final class MarketingEventTypes {

    /** 用户领取优惠券成功 */
    public static final String COUPON_RECEIVED = "COUPON_RECEIVED";

    /** 用户优惠券过期 */
    public static final String COUPON_EXPIRED = "COUPON_EXPIRED";

    /** 用户优惠券被撤销 */
    public static final String COUPON_REVOKED = "COUPON_REVOKED";

    /** 用户优惠券被订单锁定 */
    public static final String COUPON_LOCKED = "COUPON_LOCKED";

    /** 用户优惠券核销 */
    public static final String COUPON_USED = "COUPON_USED";

    /** 用户优惠券锁定释放 */
    public static final String COUPON_RELEASED = "COUPON_RELEASED";

    /** 聚合根类型：用户优惠券 */
    public static final String AGGREGATE_USER_COUPON = "USER_COUPON";

    private MarketingEventTypes() {
    }
}
