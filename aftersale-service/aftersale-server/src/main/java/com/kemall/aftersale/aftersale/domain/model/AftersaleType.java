package com.kemall.aftersale.aftersale.domain.model;

/**
 * 售后类型（aftersale_order.type）。
 */
public enum AftersaleType {

    /** 仅退款（无退货） */
    REFUND_ONLY(1),

    /** 退货退款 */
    RETURN_REFUND(2),
    ;

    private final int code;

    AftersaleType(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public static AftersaleType fromCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (AftersaleType type : values()) {
            if (type.code == code) {
                return type;
            }
        }
        return null;
    }
}
