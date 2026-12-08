package com.kemall.inventory.warehouse.domain.model;

import com.kemall.inventory.warehouse.domain.exception.WarehouseBusinessException;
import com.kemall.inventory.warehouse.domain.exception.WarehouseErrorCode;

/**
 * 仓库类型。
 */
public enum WarehouseType {

    /** 普通仓 */
    NORMAL(1),
    /** 中心仓 */
    CENTER(2),
    /** 前置仓 */
    FRONT(3),
    /** 退货仓 */
    RETURN(4),
    ;

    private final int code;

    WarehouseType(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public static WarehouseType of(Integer code) {
        if (code != null) {
            for (WarehouseType type : values()) {
                if (type.code == code) {
                    return type;
                }
            }
        }
        throw new WarehouseBusinessException(WarehouseErrorCode.WAREHOUSE_TYPE_INVALID);
    }
}
