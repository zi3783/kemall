package com.kemall.marketing.common.exception;

import com.kemall.common.contract.error.ErrorCode;

/**
 * 营销服务错误码（marketing-service 60000 段）。
 *
 * <p>分段：活动 6001x、活动版本/规则/范围 6002x、优惠券模板 6003x、
 * 用户优惠券/领取 6004x、优惠券操作（锁定/核销/释放/撤销）6005x、
 * 营销计算 6006x、权益使用 6007x、Outbox 6008x。
 * 每项显式声明 HTTP 状态码，与项目错误码规范一致。</p>
 */
public enum MarketingErrorCode implements ErrorCode {

    // ===== 活动 6001x =====
    ACTIVITY_NOT_FOUND(60010, "营销活动不存在", 404),
    ACTIVITY_STATUS_INVALID(60011, "活动当前状态不允许该操作", 409),
    ACTIVITY_TYPE_INVALID(60012, "活动类型不合法", 400),
    ACTIVITY_TIME_INVALID(60013, "活动时间不合法（结束时间须晚于开始时间）", 400),
    ACTIVITY_NO_CONFLICT(60014, "活动编号已存在", 409),
    ACTIVITY_NAME_DUPLICATE(60015, "同作用域下活动名称重复", 409),
    ACTIVITY_VERSION_NOT_PUBLISHED(60016, "活动尚未发布规则版本", 409),

    // ===== 活动版本/规则/范围 6002x =====
    ACTIVITY_VERSION_NOT_FOUND(60020, "活动版本不存在", 404),
    ACTIVITY_VERSION_STATUS_INVALID(60021, "活动版本当前状态不允许该操作", 409),
    ACTIVITY_VERSION_IMMUTABLE(60022, "已发布的活动版本不可修改", 409),
    ACTIVITY_RULE_NOT_FOUND(60023, "活动规则不存在", 404),
    ACTIVITY_RULE_INVALID(60024, "活动规则参数不合法", 400),
    ACTIVITY_SCOPE_INVALID(60025, "活动规则适用范围不合法", 400),
    ACTIVITY_RULE_NO_SCOPE(60026, "已发布规则必须至少配置一个适用范围", 400),

    // ===== 优惠券模板 6003x =====
    COUPON_TEMPLATE_NOT_FOUND(60030, "优惠券模板不存在", 404),
    COUPON_TEMPLATE_STATUS_INVALID(60031, "优惠券模板当前状态不允许该操作", 409),
    COUPON_TEMPLATE_TYPE_INVALID(60032, "优惠券类型不合法", 400),
    COUPON_TEMPLATE_NO_CONFLICT(60033, "优惠券模板编号已存在", 409),
    COUPON_TEMPLATE_SCOPE_INVALID(60034, "优惠券适用范围不合法", 400),
    COUPON_TEMPLATE_TIME_INVALID(60035, "优惠券领取或有效期不合法", 400),
    COUPON_TEMPLATE_OUT_OF_STOCK(60036, "优惠券已领完", 409),
    COUPON_TEMPLATE_NOT_IN_RECEIVE_TIME(60037, "当前不在优惠券领取时间范围内", 409),
    COUPON_TEMPLATE_NAME_DUPLICATE(60038, "优惠券模板名称已存在", 409),
    COUPON_TEMPLATE_AMOUNT_INVALID(60039, "优惠券金额参数不合法", 400),
    COUPON_TEMPLATE_VALID_INVALID(600390, "优惠券有效期参数不合法", 400),

    // ===== 用户优惠券/领取 6004x =====
    USER_COUPON_NOT_FOUND(60040, "用户优惠券不存在", 404),
    USER_COUPON_STATUS_INVALID(60041, "用户优惠券当前状态不允许该操作", 409),
    USER_COUPON_EXPIRED(60042, "优惠券已过期", 409),
    USER_COUPON_LIMIT_EXCEEDED(60043, "超过每人限领数量", 409),
    COUPON_RECEIVE_REQUEST_CONFLICT(60044, "领取请求幂等键重复但参数不一致", 409),
    COUPON_RECEIVE_REQUEST_DUPLICATE(60045, "相同领取请求正在处理中", 409),

    // ===== 优惠券操作（锁定/核销/释放/撤销）6005x =====
    COUPON_OPERATION_NOT_FOUND(60050, "优惠券操作记录不存在", 404),
    COUPON_OPERATION_IDEMPOTENCY_CONFLICT(60051, "幂等键重复但请求参数不一致", 409),
    COUPON_OPERATION_IN_PROGRESS(60052, "相同操作正在处理中，请稍后重试", 409),
    COUPON_OPERATION_STATUS_INVALID(60053, "优惠券操作状态不合法", 409),
    IDEMPOTENCY_KEY_REQUIRED(60054, "缺少幂等键（Idempotency-Key）", 400),
    IDEMPOTENCY_KEY_INVALID(60055, "幂等键不合法（长度须 ≤ 128）", 400),

    // ===== 营销计算 6006x =====
    CALCULATION_NOT_FOUND(60060, "营销计算记录不存在", 404),
    CALCULATION_STATUS_INVALID(60061, "营销计算当前状态不允许该操作", 409),
    CALCULATION_AMOUNT_INVALID(60062, "营销计算金额不合法", 400),
    CALCULATION_SNAPSHOT_INVALID(60063, "营销计算快照序列化失败", 500),

    // ===== 权益使用 6007x =====
    PROMOTION_USAGE_NOT_FOUND(60070, "营销权益使用记录不存在", 404),
    PROMOTION_USAGE_STATUS_INVALID(60071, "营销权益使用记录当前状态不允许该操作", 409),
    PROMOTION_TYPE_INVALID(60072, "营销权益类型不合法", 400),
    PROMOTION_TARGET_NOT_FOUND(60073, "营销权益目标（活动/优惠券）不存在", 404),
    PROMOTION_USAGE_DUPLICATE(60074, "同一子订单同一权益重复使用", 409),

    // ===== Outbox 6008x =====
    OUTBOX_STATUS_INVALID(60080, "Outbox 消息状态不合法", 500),
    OUTBOX_NOT_FOUND(60081, "Outbox 消息不存在", 404),
    OUTBOX_RETRY_INVALID(60082, "Outbox 消息当前状态不允许重投", 409),
    OUTBOX_PAYLOAD_INVALID(60083, "Outbox 事件载荷序列化失败", 500),
    ;

    private final int code;

    private final String message;

    private final int httpStatus;

    MarketingErrorCode(int code, String message, int httpStatus) {
        this.code = code;
        this.message = message;
        this.httpStatus = httpStatus;
    }

    @Override
    public Integer getCode() {
        return code;
    }

    @Override
    public String getMessage() {
        return message;
    }

    @Override
    public int httpStatus() {
        return httpStatus;
    }
}
