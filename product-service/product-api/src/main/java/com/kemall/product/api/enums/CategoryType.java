package com.kemall.product.api.enums;

/**
 * 分类作用域：1=平台，2=店铺。
 */
public enum CategoryType {

    PLATFORM(1),

    SHOP(2),
    ;

    private final int code;

    CategoryType(int code) {
        this.code = code;
    }

    public int getCode() {
        return code;
    }

    public static CategoryType fromCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (CategoryType type : values()) {
            if (type.code == code) {
                return type;
            }
        }
        return null;
    }
}
