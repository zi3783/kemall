package com.kemall.product.api.enums;

/**
 * 属性状态：0=禁用，1=启用。
 */
public enum AttributeStatus {

    DISABLED(0),

    ENABLED(1),
    ;

    private final int code;

    AttributeStatus(int code) {
        this.code = code;
    }

    public int getCode() {
        return code;
    }

    public static AttributeStatus fromCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (AttributeStatus status : values()) {
            if (status.code == code) {
                return status;
            }
        }
        return null;
    }
}
