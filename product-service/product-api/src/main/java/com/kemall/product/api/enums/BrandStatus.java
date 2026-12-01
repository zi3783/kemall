package com.kemall.product.api.enums;

/**
 * 品牌状态：0=禁用，1=启用。
 */
public enum BrandStatus {

    DISABLED(0),

    ENABLED(1),
    ;

    private final int code;

    BrandStatus(int code) {
        this.code = code;
    }

    public int getCode() {
        return code;
    }

    public static BrandStatus fromCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (BrandStatus status : values()) {
            if (status.code == code) {
                return status;
            }
        }
        return null;
    }
}
