package com.kemall.inventory.warehouse.domain.exception;

import com.kemall.common.contract.error.ErrorCode;

/**
 * 店铺仓库绑定子域错误码（库存服务 44000 段：binding 4402x）。
 */
public enum BindingErrorCode implements ErrorCode {

    BINDING_NOT_FOUND(44021, "店铺仓库绑定不存在", 404),

    BINDING_SHOP_REQUIRED(44022, "绑定时店铺不能为空", 400),

    BINDING_OWNERSHIP_DENIED(44023, "无权绑定该仓库", 403),

    BINDING_WAREHOUSE_DISABLED(44024, "仓库已停用，无法绑定", 400),

    BINDING_PRIORITY_INVALID(44025, "优先级不合法", 400),

    BINDING_CONFLICT(44026, "绑定关系并发冲突，请重试", 409),

    BINDING_LOCK_TIMEOUT(44027, "设置默认仓库繁忙，请重试", 409),

    BINDING_STATUS_INVALID(44028, "绑定状态不合法", 400),
    ;

    private final Integer code;

    private final String message;

    private final int httpStatus;

    BindingErrorCode(Integer code, String message, int httpStatus) {
        this.code = code;
        this.message = message;
        this.httpStatus = httpStatus;
    }

    @Override
    public Integer getCode() {
        return code;
    }

    @Override
    public String getMessage() {
        return message;
    }

    @Override
    public int httpStatus() {
        return httpStatus;
    }
}
