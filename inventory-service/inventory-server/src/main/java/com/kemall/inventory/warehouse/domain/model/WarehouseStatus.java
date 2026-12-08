package com.kemall.inventory.warehouse.domain.model;

import com.kemall.inventory.warehouse.domain.exception.WarehouseBusinessException;
import com.kemall.inventory.warehouse.domain.exception.WarehouseErrorCode;

/**
 * 仓库状态。
 */
public enum WarehouseStatus {

    /** 启用 */
    ENABLED(1),
    /** 停用 */
    DISABLED(2),
    ;

    private final int code;

    WarehouseStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public static WarehouseStatus of(Integer code) {
        if (code != null) {
            for (WarehouseStatus status : values()) {
                if (status.code == code) {
                    return status;
                }
            }
        }
        throw new WarehouseBusinessException(WarehouseErrorCode.WAREHOUSE_STATUS_INVALID);
    }
}
