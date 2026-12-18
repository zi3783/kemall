package com.kemall.trace.order.domain.model;

import com.kemall.trace.order.domain.exception.OrderBusinessException;
import com.kemall.trace.order.domain.exception.OrderErrorCode;

import java.util.Map;

/**
 * 支付记录状态（order_payment_record.payment_status）。
 *
 * <p>与 Pay 服务支付单状态投影对齐；退款态（5/6/7）由 Pay 退款结果回写。</p>
 */
public enum PaymentRecordStatus {

    /** 待支付 */
    UNPAID(0),

    /** 支付中 */
    CHARGING(1),

    /** 成功 */
    SUCCESS(2),

    /** 关闭 */
    CLOSED(3),

    /** 失败 */
    FAILED(4),

    /** 退款中 */
    REFUNDING(5),

    /** 部分退款 */
    PARTIALLY_REFUNDED(6),

    /** 已退款 */
    REFUNDED(7),

    /** 支付单创建中（下单 Confirm 同事务写的占位态，由 PAYMENT_CREATED 事件终结） */
    CREATE_PENDING(8),
    ;

    private final int code;

    PaymentRecordStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    /**
     * 可关闭的状态：0 待支付 / 1 支付中。
     */
    public boolean isClosable() {
        return this == UNPAID || this == CHARGING;
    }

    /**
     * 占位态（8 支付单创建中）：支付单号尚未回写。
     */
    public boolean isPlaceholder() {
        return this == CREATE_PENDING;
    }

    /**
     * 退款态：5/6/7。
     */
    public boolean isRefundState() {
        return this == REFUNDING || this == PARTIALLY_REFUNDED || this == REFUNDED;
    }

    public static PaymentRecordStatus fromCode(Integer code) {
        if (code == null) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_PAYMENT_RECORD_STATUS_INVALID);
        }
        for (PaymentRecordStatus status : values()) {
            if (status.code == code) {
                return status;
            }
        }
        throw new OrderBusinessException(OrderErrorCode.ORDER_PAYMENT_RECORD_STATUS_INVALID,
                Map.of("code", code));
    }
}
