package com.kemall.aftersale.aftersale.domain.exception;

import com.kemall.common.contract.error.ErrorCode;

/**
 * 售后服务错误码（aftersale-service 52000 段）。
 *
 * <p>分段：售后单 5201x、幂等 5202x、审核 5203x、退货包裹 5204x、
 * 物流轨迹 5205x、验收 5206x、退款编排 5207x、退货入库 5208x。
 * 每项显式声明 HTTP 状态码，与项目错误码规范一致。</p>
 */
public enum AftersaleErrorCode implements ErrorCode {

    // 售后单 5201x
    AFTERSALE_NOT_FOUND(52011, "售后单不存在", 404),
    AFTERSALE_STATUS_INVALID(52012, "售后单当前状态不允许该操作", 409),
    AFTERSALE_OWNERSHIP_INVALID(52013, "售后单归属校验失败", 403),
    AFTERSALE_ITEM_INVALID(52014, "售后商品明细不合法", 400),
    AFTERSALE_PAYLOAD_INVALID(52015, "售后申请载荷不合法", 400),
    AFTERSALE_ORDER_NOT_APPLICABLE(52016, "订单当前状态不可申请售后", 409),
    AFTERSALE_QUANTITY_EXCEEDED(52017, "售后数量超出可售后余量", 409),
    AFTERSALE_CONCURRENT_MODIFIED(52018, "售后单已被修改，请重试", 409),
    AFTERSALE_TYPE_MISMATCH(52019, "售后类型与操作不匹配", 409),

    // 幂等 5202x
    IDEMPOTENCY_CONFLICT(52021, "幂等键重复但请求参数不一致", 409),
    OPERATION_IN_PROGRESS(52022, "相同幂等键的请求正在处理中，请稍后重试", 409),

    // 审核 5203x
    AUDIT_STATUS_INVALID(52031, "售后单当前状态不允许审核", 409),
    AUDIT_AMOUNT_INVALID(52032, "审核通过金额不合法", 400),
    AUDIT_ROUND_CONFLICT(52033, "审核轮次冲突，请刷新后重试", 409),

    // 退货包裹 5204x
    SHIPMENT_NOT_FOUND(52041, "退货包裹不存在", 404),
    SHIPMENT_STATUS_INVALID(52042, "退货包裹当前状态不允许该操作", 409),
    SHIPMENT_QUANTITY_EXCEEDED(52043, "退货数量超出审核通过数量", 409),
    SHIPMENT_TRACKING_DUPLICATED(52044, "物流单号已被其他退货包裹占用", 409),
    SHIPMENT_CARRIER_FIELDS_INVALID(52045, "物流公司编码与运单号必须同时提供或同时为空", 400),
    SHIPMENT_QTY_REQUIRED(52046, "退货包裹必须包含商品数量", 400),

    // 物流轨迹 5205x
    LOGISTICS_PAYLOAD_INVALID(52051, "物流轨迹载荷不合法", 400),
    LOGISTICS_SIGNATURE_INVALID(52052, "物流回调验签失败", 401),

    // 验收 5206x
    INSPECTION_STATUS_INVALID(52061, "退货包裹当前状态不允许验收", 409),
    INSPECTION_QTY_INVALID(52062, "验收数量不合法：签收数必须等于通过数与拒绝数之和", 400),
    INSPECTION_ROUND_CONFLICT(52063, "验收轮次冲突，请刷新后重试", 409),

    // 退款编排 5207x
    REFUND_STATUS_INVALID(52071, "售后单当前状态不允许发起退款", 409),
    REFUND_RPC_FAILED(52072, "退款单创建失败，请稍后重试", 502),
    REFUND_RECORD_DUPLICATED(52073, "退款记录重复", 409),

    // 退货入库 5208x
    INBOUND_RPC_FAILED(52081, "退货入库失败，请稍后重试", 502),
    ;

    private final Integer code;

    private final String message;

    private final int httpStatus;

    AftersaleErrorCode(Integer code, String message, int httpStatus) {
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
