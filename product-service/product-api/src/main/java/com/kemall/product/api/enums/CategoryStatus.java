package com.kemall.product.api.enums;

/**
 * 分类状态：0=禁用，1=启用。
 */
public enum CategoryStatus {

    DISABLED(0),

    ENABLED(1),
    ;

    private final int code;

    CategoryStatus(int code) {
        this.code = code;
    }

    public int getCode() {
        return code;
    }

    public static CategoryStatus fromCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (CategoryStatus status : values()) {
            if (status.code == code) {
                return status;
            }
        }
        return null;
    }
}
