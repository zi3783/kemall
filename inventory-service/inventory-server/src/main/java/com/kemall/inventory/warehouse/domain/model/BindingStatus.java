package com.kemall.inventory.warehouse.domain.model;

import com.kemall.inventory.warehouse.domain.exception.BindingErrorCode;
import com.kemall.inventory.warehouse.domain.exception.WarehouseBusinessException;

/**
 * 店铺仓库绑定状态。
 */
public enum BindingStatus {

    /** 启用 */
    ENABLED(1),
    /** 停用 */
    DISABLED(2),
    ;

    private final int code;

    BindingStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public static BindingStatus of(Integer code) {
        if (code != null) {
            for (BindingStatus status : values()) {
                if (status.code == code) {
                    return status;
                }
            }
        }
        throw new WarehouseBusinessException(BindingErrorCode.BINDING_STATUS_INVALID);
    }
}
