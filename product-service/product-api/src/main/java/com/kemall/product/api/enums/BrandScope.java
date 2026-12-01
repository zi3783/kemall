package com.kemall.product.api.enums;

/**
 * 品牌作用域：1=平台，2=租户。
 */
public enum BrandScope {

    PLATFORM(1),

    TENANT(2),
    ;

    private final int code;

    BrandScope(int code) {
        this.code = code;
    }

    public int getCode() {
        return code;
    }

    public static BrandScope fromCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (BrandScope scope : values()) {
            if (scope.code == code) {
                return scope;
            }
        }
        return null;
    }
}
