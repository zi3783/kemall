package com.kemall.product.category.domain.exception;

import com.kemall.common.contract.error.ErrorCode;

/**
 * 分类子域错误码（商品服务 30000 段，分类占用 3001x）。
 */
public enum CategoryErrorCode implements ErrorCode {

    CATEGORY_NAME_DUPLICATED(30010, "同级分类名称已存在", 409),

    CATEGORY_REQUEST_INVALID(30011, "分类操作参数不合法", 400),

    CATEGORY_SCOPE_REQUIRED(30012, "当前工作空间不允许执行该分类操作", 403),

    CATEGORY_NOT_FOUND(30013, "分类不存在", 404),

    CATEGORY_CODE_DUPLICATED(30014, "分类编码已存在", 409),

    CATEGORY_PARENT_INVALID(30015, "父分类不合法", 400),

    CATEGORY_PARENT_NOT_FOUND(30016, "父分类不存在", 404),

    CATEGORY_CYCLE_DETECTED(30017, "父分类不能是自身或其子分类", 400),

    CATEGORY_HAS_CHILDREN(30018, "存在子分类，无法删除", 409),

    CATEGORY_REFERENCED_BY_SPU(30019, "分类已被商品引用，无法删除", 409),
    ;

    private final Integer code;

    private final String message;

    private final int httpStatus;

    CategoryErrorCode(Integer code, String message, int httpStatus) {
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
