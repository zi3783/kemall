package com.kemall.product.api.enums;

/**
 * 属性作用域：1=平台属性（全局共享），2=店铺属性（租户内店铺专属）。
 */
public enum AttributeScope {

    PLATFORM(1),

    SHOP(2),
    ;

    private final int code;

    AttributeScope(int code) {
        this.code = code;
    }

    public int getCode() {
        return code;
    }

    public static AttributeScope fromCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (AttributeScope scope : values()) {
            if (scope.code == code) {
                return scope;
            }
        }
        return null;
    }
}
