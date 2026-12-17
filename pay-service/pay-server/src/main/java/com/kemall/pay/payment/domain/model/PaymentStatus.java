package com.kemall.pay.payment.domain.model;

import com.kemall.pay.payment.domain.exception.PayBusinessException;
import com.kemall.pay.payment.domain.exception.PayErrorCode;

import java.util.Map;

/**
 * 支付单状态（pay_db.payment.status）。
 *
 * <p>与交易服务 order_payment_record.payment_status 不是同一字典，
 * 交易侧投影时须做映射（Trade 侧负责）。</p>
 */
public enum PaymentStatus {

    /** 待支付 */
    UNPAID(0),

    /** 处理中（已向执行方发起支付，结果未知） */
    CHARGING(1),

    /** 支付成功 */
    SUCCESS(2),

    /** 支付失败（明确失败） */
    FAILED(3),

    /** 已关闭 */
    CLOSED(4),

    /** 部分退款 */
    PARTIALLY_REFUNDED(5),

    /** 全额退款 */
    REFUNDED(6),
    ;

    private final int code;

    PaymentStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    /**
     * 可关闭：0 待支付 / 1 处理中（处理中关闭需先确认执行结果，V1 由关闭原因驱动）。
     */
    public boolean isClosable() {
        return this == UNPAID || this == CHARGING;
    }

    /**
     * 资金已到手（成功或已发生退款）：关闭必须拒绝，只能走退款。
     */
    public boolean isPaid() {
        return this == SUCCESS || this == PARTIALLY_REFUNDED || this == REFUNDED;
    }

    public boolean isClosed() {
        return this == CLOSED;
    }

    public static PaymentStatus fromCode(Integer code) {
        if (code == null) {
            throw new PayBusinessException(PayErrorCode.PAY_STATUS_INVALID);
        }
        for (PaymentStatus status : values()) {
            if (status.code == code) {
                return status;
            }
        }
        throw new PayBusinessException(PayErrorCode.PAY_STATUS_INVALID, Map.of("code", code));
    }
}
