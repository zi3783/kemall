package com.kemall.trade.order.domain.exception;

import com.kemall.common.contract.error.ErrorCode;

/**
 * 订单子域错误码（trace-service 45000 段：order 4501x）。
 *
 * <p>每项显式声明 HTTP 状态码，与项目错误码规范一致。</p>
 */
public enum OrderErrorCode implements ErrorCode {

    ORDER_NOT_FOUND(45011, "订单不存在", 404),

    ORDER_STATUS_INVALID(45012, "订单状态不允许该操作", 409),

    ORDER_CANCEL_INELIGIBLE(45013, "订单当前状态不可取消", 409),

    ORDER_CANCEL_ALREADY_REQUESTED(45014, "订单已存在取消申请", 409),

    ORDER_AMOUNT_INVALID(45015, "订单金额不合法", 400),

    ORDER_ITEM_INVALID(45016, "订单商品明细不合法", 400),

    ORDER_REFUND_EXCEED_LIMIT(45017, "退款数量或金额超出可退范围", 409),

    ORDER_PAYMENT_RECORD_INVALID(45018, "支付记录信息不合法", 400),

    ORDER_PAYMENT_RECORD_STATUS_INVALID(45019, "支付记录状态不允许该操作", 409),

    ORDER_RESERVATION_STATE_INVALID(45020, "订单库存预占状态不允许该操作", 409),

    ORDER_CONCURRENT_MODIFIED(45021, "订单已被修改，请重试", 409),

    ORDER_CART_EMPTY(45022, "购物车无可结算商品", 400),

    ORDER_CURRENCY_MISMATCH(45023, "跨店铺/跨币种金额禁止汇总，币种不一致", 400),

    ORDER_SKU_SNAPSHOT_INVALID(45024, "SKU 不存在或已下架", 400),

    ORDER_INVALID_ITEM(45025, "存在失效商品，禁止下单", 400),

    ORDER_UPSTREAM_RPC_FAILED(45026, "上游服务调用失败（购物车/商品/库存）", 502),

    ORDER_REFUND_QUANTITY_INVALID(45051, "退款数量或商品明细非法", 400),

    ORDER_REFUND_AMOUNT_EXCEEDED(45052, "退款金额超出剩余可退金额", 409),

    ORDER_REFUND_RPC_FAILED(45053, "支付服务退款失败", 502),

    ORDER_COMPENSATE_FAILED(45054, "库存补偿入库失败", 502),

    ORDER_OWNERSHIP_INVALID(45055, "订单归属校验失败", 403),

    ORDER_PAYMENT_CLOSE_FAILED(45056, "支付单关闭失败", 502),

    ORDER_FULFILLMENT_STATE_INVALID(45061, "订单履约状态不允许该事件", 409),

    ORDER_SHIPPED_EVENT_DUPLICATED(45062, "发货事件重复（幂等忽略）", 409),

    ORDER_NOT_FULFILLING(45063, "订单不在履约中", 409),

    ORDER_RECEIVED_EVENT_DUPLICATED(45064, "签收事件重复（幂等忽略）", 409),

    ORDER_REFUND_STATUS_INVALID(45065, "退款单状态不允许该操作", 409),

    ORDER_PAYMENT_CREATING(45066, "支付单创建中，请稍后重试", 409),

    ORDER_PAYMENT_NOT_PAYABLE(45067, "订单当前状态不可发起支付", 409),

    ORDER_PAYMENT_EXECUTE_FAILED(45068, "发起支付执行失败", 502),

    ORDER_RECEIVER_REQUIRED(45069, "收货地址信息不完整", 400),

    ORDER_MARKETING_RPC_FAILED(45070, "营销服务调用失败", 502),

    ORDER_COUPON_UNAVAILABLE(45071, "优惠券不可用", 409),

    ORDER_MARKETING_AMOUNT_INVALID(45072, "营销优惠金额校验失败", 400),

    ORDER_SETTLEMENT_EXPIRED(45073, "结算结果已失效，请重新结算", 409),

    ORDER_SETTLEMENT_REQUIRED(45074, "缺少结算试算结果", 400),

    ORDER_SETTLEMENT_CONSUMED(45075, "结算结果已被使用，请重新结算", 409),

    ORDER_SECKILL_MESSAGE_INVALID(45080, "秒杀消息内容非法", 400),

    ORDER_SECKILL_REQUEST_NOT_READY(45081, "秒杀请求未成功，忽略本次消息", 409),

    ORDER_SECKILL_SKU_UNAVAILABLE(45082, "秒杀商品不可售", 409),

    ORDER_SECKILL_CONFIG_EXPIRED(45084, "秒杀配置缺失或活动已结束", 409),

    ORDER_SALE_MODE_CONFLICT(45085, "该商品仅支持秒杀购买", 409),

    ORDER_NOT_SECKILL_SKU(45086, "非秒杀商品不支持秒杀下单", 409),
    ;

    private final Integer code;

    private final String message;

    private final int httpStatus;

    OrderErrorCode(Integer code, String message, int httpStatus) {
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
