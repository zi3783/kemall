package com.kemall.common.contract.error;

/**
 * 通用错误码。
 */
public enum ErrorCodes implements ErrorCode {

    PARAM_INVALID(40000, "参数校验失败"),
    TENANT_REQUIRED(40001, "缺少租户上下文"),
    SHOP_REQUIRED(40002, "缺少店铺上下文"),
    CONSUMER_SPACE_REQUIRED(40003, "缺少消费者空间上下文"),
    UNAUTHORIZED(40100, "未登录或登录已过期"),
    FORBIDDEN(40300, "无访问权限"),
    NOT_FOUND(40400, "资源不存在"),
    CONFLICT(40900, "数据冲突"),
    TOO_MANY_REQUESTS(42900, "请求过于频繁"),
    SYSTEM_ERROR(50000, "系统繁忙，请稍后再试"),
    ;

    private final Integer code;
    private final String message;

    ErrorCodes(Integer code, String message) {
        this.code = code;
        this.message = message;
    }

    @Override
    public Integer getCode() {
        return code;
    }

    @Override
    public String getMessage() {
        return message;
    }
}
