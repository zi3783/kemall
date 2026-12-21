package com.kemall.fulfill.fulfillment.domain.exception;

import com.kemall.common.contract.error.ErrorCode;

/**
 * 履约子域错误码（fulfill-service 47000 段；履约单 4701x、发货单 4702x）。
 *
 * <p>每项显式声明 HTTP 状态码，与项目错误码规范一致。</p>
 */
public enum FulfillErrorCode implements ErrorCode {

    FULFILLMENT_NOT_FOUND(47011, "履约单不存在", 404),

    FULFILLMENT_STATUS_INVALID(47012, "履约单状态不允许该操作", 409),

    FULFILLMENT_PAYLOAD_INVALID(47013, "订单已支付事件载荷不合法", 400),

    FULFILLMENT_RECEIVER_REQUIRED(47014, "收货地址信息不完整", 400),

    FULFILLMENT_OWNERSHIP_INVALID(47015, "履约单归属校验失败", 403),

    FULFILLMENT_ITEM_INVALID(47016, "履约商品明细不合法", 400),

    SHIPMENT_NOT_FOUND(47017, "发货单不存在", 404),

    SHIPMENT_STATUS_INVALID(47018, "包裹当前状态不允许该操作", 409),

    SHIPMENT_ITEM_INVALID(47021, "发货商品明细不合法", 400),

    SHIPMENT_QUANTITY_EXCEEDED(47022, "发货数量超出待发货数量", 409),

    SHIPMENT_TRACKING_DUPLICATED(47023, "物流单号已被其他包裹占用", 409),

    SHIPMENT_CARRIER_FIELDS_INVALID(47024, "物流公司编码与运单号必须同时提供或同时为空", 400),

    SHIPMENT_CONCURRENT_MODIFIED(47025, "履约单已被修改，请重试", 409),

    SHIPMENT_IDEMPOTENCY_CONFLICT(47026, "幂等键重复但请求参数不一致", 409),

    SHIPMENT_OPERATION_IN_PROGRESS(47027, "相同幂等键的请求正在处理中，请稍后重试", 409),

    LOGISTICS_PAYLOAD_INVALID(47032, "物流轨迹载荷不合法", 400),

    LOGISTICS_SIGNATURE_INVALID(47033, "物流回调验签失败", 401),

    LOGISTICS_PROVIDER_UNAVAILABLE(47034, "物流服务商调用失败，请稍后重试", 502),

    RECEIVE_STATUS_INVALID(47041, "包裹或履约单当前状态不允许签收", 409),
    ;

    private final Integer code;

    private final String message;

    private final int httpStatus;

    FulfillErrorCode(Integer code, String message, int httpStatus) {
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
