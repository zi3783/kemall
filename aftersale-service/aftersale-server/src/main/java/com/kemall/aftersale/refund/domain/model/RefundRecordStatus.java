package com.kemall.aftersale.refund.domain.model;

/**
 * 售后退款单状态（aftersale_refund_record.status，与 Trade 退款单一致）。
 */
public enum RefundRecordStatus {

    /** 申请中 */
    APPLIED(0),

    /** 审核通过 */
    APPROVED(1),

    /** 退款处理中 */
    PROCESSING(2),

    /** 成功 */
    SUCCESS(3),

    /** 失败 */
    FAILED(4),

    /** 关闭 */
    CLOSED(5),
    ;

    private final int code;

    RefundRecordStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public boolean isFinal() {
        return this == SUCCESS || this == FAILED || this == CLOSED;
    }

    public static RefundRecordStatus fromCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (RefundRecordStatus status : values()) {
            if (status.code == code) {
                return status;
            }
        }
        return null;
    }
}
