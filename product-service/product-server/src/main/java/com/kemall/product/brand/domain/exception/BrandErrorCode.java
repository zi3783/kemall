package com.kemall.product.brand.domain.exception;

import com.kemall.common.contract.error.ErrorCode;

/**
 * 品牌子域错误码（商品服务 30000 段，品牌占用 3002x）。
 */
public enum BrandErrorCode implements ErrorCode {

    BRAND_REQUEST_INVALID(30021, "品牌操作参数不合法", 400),

    BRAND_SCOPE_REQUIRED(30022, "当前工作空间不允许执行该品牌操作", 403),

    BRAND_NOT_FOUND(30023, "品牌不存在", 404),

    BRAND_CODE_DUPLICATED(30024, "品牌编码已存在", 409),

    BRAND_NAME_DUPLICATED(30025, "品牌名称已存在", 409),

    BRAND_REFERENCED_BY_SPU(30026, "品牌已被商品引用，无法删除", 409),

    BRAND_NOT_USABLE(30027, "品牌不存在或不在当前租户可用范围内", 403),

    BRAND_DUPLICATED(30028, "品牌编码或名称已存在", 409),
    ;

    private final Integer code;

    private final String message;

    private final int httpStatus;

    BrandErrorCode(Integer code, String message, int httpStatus) {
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
