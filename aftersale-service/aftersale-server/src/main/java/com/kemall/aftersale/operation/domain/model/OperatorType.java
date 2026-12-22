package com.kemall.aftersale.operation.domain.model;

/**
 * 操作者类型（aftersale_operation.operator_type / aftersale_log.operator_type）。
 */
public enum OperatorType {

    /** 消费者 */
    CONSUMER(1),

    /** 商家员工 */
    SHOP_STAFF(2),

    /** 平台管理员 */
    PLATFORM_ADMIN(3),

    /** 系统 */
    SYSTEM(4),
    ;

    private final int code;

    OperatorType(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public static OperatorType fromCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (OperatorType type : values()) {
            if (type.code == code) {
                return type;
            }
        }
        return null;
    }
}
