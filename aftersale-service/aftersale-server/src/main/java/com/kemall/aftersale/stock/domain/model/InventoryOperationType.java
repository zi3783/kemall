package com.kemall.aftersale.stock.domain.model;

/**
 * 售后库存操作类型（aftersale_inventory_record.operation_type）。
 */
public enum InventoryOperationType {

    /** 退货入库 */
    RETURN_INBOUND(1),

    /** 其他库存调整（V1 预留） */
    OTHER_ADJUST(2),
    ;

    private final int code;

    InventoryOperationType(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public static InventoryOperationType fromCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (InventoryOperationType type : values()) {
            if (type.code == code) {
                return type;
            }
        }
        return null;
    }
}
