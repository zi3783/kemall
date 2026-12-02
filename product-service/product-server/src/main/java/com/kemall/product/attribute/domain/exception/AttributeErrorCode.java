package com.kemall.product.attribute.domain.exception;

import com.kemall.common.contract.error.ErrorCode;

/**
 * 属性子域错误码（商品服务 30000 段：属性定义 3003x，分类属性 3004x，SPU 属性值 3005x）。
 */
public enum AttributeErrorCode implements ErrorCode {

    ATTRIBUTE_REQUEST_INVALID(30031, "属性操作参数不合法", 400),

    ATTRIBUTE_NOT_FOUND(30032, "属性不存在", 404),

    ATTRIBUTE_CODE_DUPLICATED(30033, "属性编码已存在", 409),

    ATTRIBUTE_OPTIONS_INVALID(30034, "属性选项配置不合法", 400),

    ATTRIBUTE_DISABLED(30035, "属性已禁用", 400),

    ATTRIBUTE_IN_USE(30036, "属性已被分类或商品使用，无法删除", 409),

    ATTRIBUTE_SCOPE_REQUIRED(30037, "当前工作空间不允许执行该属性操作", 403),

    ATTRIBUTE_NOT_USABLE(30038, "属性在当前店铺不可用", 400),

    CATEGORY_ATTRIBUTE_REQUEST_INVALID(30041, "分类属性操作参数不合法", 400),

    CATEGORY_ATTRIBUTE_CATEGORY_NOT_FOUND(30042, "分类不存在", 404),

    CATEGORY_ATTRIBUTE_NOT_FOUND(30043, "分类未关联该属性", 404),

    CATEGORY_ATTRIBUTE_DUPLICATED(30044, "分类已关联该属性", 409),

    CATEGORY_ATTRIBUTE_CATEGORY_TYPE_FORBIDDEN(30045, "仅店铺分类可以配置属性模板", 400),

    CATEGORY_ATTRIBUTE_REQUIRED_REMOVE_FORBIDDEN(30046, "必填属性不允许从分类移除", 409),

    SPU_ATTRIBUTE_VALUE_REQUEST_INVALID(30051, "商品属性值参数不合法", 400),

    SPU_ATTRIBUTE_VALUE_SPU_NOT_FOUND(30052, "商品不存在", 404),

    SPU_ATTRIBUTE_VALUE_NOT_FOUND(30053, "商品属性值不存在", 404),

    SPU_ATTRIBUTE_VALUE_TYPE_INVALID(30054, "属性值与属性类型不匹配", 400),

    SPU_ATTRIBUTE_VALUE_OPTION_INVALID(30055, "属性值不在可选范围内", 400),

    SPU_ATTRIBUTE_VALUE_REQUIRED_MISSING(30056, "缺少必填属性值", 409),

    SPU_ATTRIBUTE_VALUE_DUPLICATED(30057, "属性值重复提交", 409),

    SPU_ATTRIBUTE_VALUE_REQUIRED_DELETE_FORBIDDEN(30058, "必填属性值不允许删除", 409),

    SPU_ATTRIBUTE_VALUE_SCOPE_REQUIRED(30059, "必须在店铺空间维护商品属性值", 403),

    SPU_ATTRIBUTE_LOCKED_ON_SHELF(30060, "上架中商品不允许修改必填属性", 409),
    ;

    private final Integer code;

    private final String message;

    private final int httpStatus;

    AttributeErrorCode(Integer code, String message, int httpStatus) {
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
