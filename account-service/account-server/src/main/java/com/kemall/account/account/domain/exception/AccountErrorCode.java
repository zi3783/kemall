package com.kemall.account.account.domain.exception;

import com.kemall.common.contract.error.ErrorCode;

/**
 * 账户服务错误码（account-service 53000 段）。
 *
 * <p>分段：账户 5301x、资金操作/幂等 5302x、资金交易 5303x、冻结 5304x、
 * 手工调整 5305x、Outbox 5306x。每项显式声明 HTTP 状态码，与项目错误码规范一致。</p>
 */
public enum AccountErrorCode implements ErrorCode {

    // 账户 5301x
    ACCOUNT_NOT_FOUND(53011, "账户不存在", 404),
    ACCOUNT_STATUS_INVALID(53012, "账户当前状态不允许该操作", 409),
    ACCOUNT_OWNER_TYPE_INVALID(53013, "账户归属类型不合法", 400),
    ACCOUNT_TYPE_INVALID(53014, "账户类型不合法", 400),
    ACCOUNT_CURRENCY_INVALID(53015, "币种不合法（须为 ISO 4217 三位大写代码）", 400),
    ACCOUNT_AMOUNT_INVALID(53016, "金额不合法", 400),
    ACCOUNT_BALANCE_INSUFFICIENT(53017, "账户可用余额不足", 409),
    ACCOUNT_BALANCE_INVARIANT_BROKEN(53018, "账户余额守恒校验失败", 500),
    ACCOUNT_VERSION_CONFLICT(53019, "账户已被并发修改，请重试", 409),

    // 资金操作与幂等 5302x
    OPERATION_STATUS_INVALID(53021, "资金操作状态不合法", 409),
    IDEMPOTENCY_CONFLICT(53022, "幂等键重复但请求参数不一致", 409),
    OPERATION_IN_PROGRESS(53023, "相同幂等键的请求正在处理中，请稍后重试", 409),

    // 资金交易 5303x
    TRANSACTION_TYPE_INVALID(53031, "资金交易类型不合法", 400),
    TRANSACTION_STATUS_INVALID(53032, "资金交易状态不合法", 400),

    // 冻结 5304x
    FREEZE_STATUS_INVALID(53041, "冻结记录当前状态不允许该操作", 409),

    // 手工调整 5305x
    ADJUSTMENT_TYPE_INVALID(53051, "调整方向不合法", 400),
    ADJUSTMENT_STATUS_INVALID(53052, "调整单当前状态不允许该操作", 409),

    // Outbox 5306x
    OUTBOX_STATUS_INVALID(53061, "Outbox 消息状态不合法", 500),
    ;

    private final int code;

    private final String message;

    private final int httpStatus;

    AccountErrorCode(int code, String message, int httpStatus) {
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
