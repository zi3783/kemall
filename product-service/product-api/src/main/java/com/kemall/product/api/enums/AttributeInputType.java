package com.kemall.product.api.enums;

/**
 * 属性输入类型：1=文本，2=数值，3=单选，4=多选，5=布尔。
 */
public enum AttributeInputType {

    TEXT(1),

    NUMBER(2),

    SELECT(3),

    MULTI_SELECT(4),

    BOOLEAN(5),
    ;

    private final int code;

    AttributeInputType(int code) {
        this.code = code;
    }

    public int getCode() {
        return code;
    }

    /** 是否需要配置选项（单选、多选）。 */
    public boolean requiresOptions() {
        return this == SELECT || this == MULTI_SELECT;
    }

    public static AttributeInputType fromCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (AttributeInputType type : values()) {
            if (type.code == code) {
                return type;
            }
        }
        return null;
    }
}
