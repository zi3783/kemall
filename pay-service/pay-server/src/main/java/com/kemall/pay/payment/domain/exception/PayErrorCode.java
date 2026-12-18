package com.kemall.pay.payment.domain.exception;

import com.kemall.common.contract.error.ErrorCode;

/**
 * 支付子域错误码（支付服务 46000 段）。
 */
public enum PayErrorCode implements ErrorCode {

    PAY_AMOUNT_INVALID(46011, "支付金额不合法", 400),

    PAY_ORDER_REQUIRED(46012, "支付单关联订单信息缺失", 400),

    PAY_NOT_FOUND(46013, "支付单不存在", 404),

    PAY_STATUS_INVALID(46014, "支付单状态不允许该操作", 409),

    PAY_CLOSE_CONFLICT(46015, "支付单已支付或已发生退款，禁止关闭", 409),

    PAY_CONCURRENT_MODIFIED(46016, "支付单已被修改，请重试", 409),

    PAY_IDEMPOTENCY_CONFLICT(46017, "同一幂等键已绑定不同请求，禁止重放", 409),

    PAY_IDEMPOTENCY_IN_PROGRESS(46018, "同一幂等请求正在处理中，请稍后重试", 409),

    PAY_IDEMPOTENCY_FAILED(46019, "该幂等键对应的请求已最终失败", 409),

    PAY_REFUND_NOT_SUPPORTED(46020, "退款能力尚未开放", 501),

    PAY_CLOSE_REASON_INVALID(46021, "关闭原因类型不合法", 400),

    PAY_EXECUTE_CONFLICT(46022, "支付执行与当前支付单状态冲突", 409),

    PAY_ATTEMPT_STATUS_INVALID(46023, "支付执行尝试状态不允许该操作", 409),

    PAY_NO_PENDING_ATTEMPT(46024, "当前无待执行或处理中的支付尝试", 409),

    PAY_PROVIDER_STUB_ERROR(46025, "桩支付通道执行出错", 502),

    PAY_REFUND_CONFLICT(46026, "支付单当前状态不允许退款", 409),

    PAY_REFUND_AMOUNT_EXCEEDED(46027, "退款金额超出可退范围", 409),

    PAY_REFUND_STATUS_INVALID(46028, "退款单状态不允许该操作", 409),
    ;

    private final Integer code;

    private final String message;

    private final int httpStatus;

    PayErrorCode(Integer code, String message, int httpStatus) {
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
