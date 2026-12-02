package com.kemall.product.spu.domain.exception;

import com.kemall.common.contract.error.ErrorCode;

/**
 * SPU 子域错误码（商品服务 30000 段：SPU 基础 3010x，分类关联 3012x，生命周期与发布 3013x）。
 */
public enum SpuErrorCode implements ErrorCode {

    SPU_REQUEST_INVALID(30101, "SPU 操作参数不合法", 400),

    SPU_NOT_FOUND(30102, "商品不存在", 404),

    SPU_CODE_DUPLICATED(30103, "SPU 编码已存在", 409),

    SPU_SCOPE_REQUIRED(30104, "必须在店铺空间维护商品", 403),

    SPU_VERSION_CONFLICT(30106, "商品已被他人修改，请刷新后重试", 409),

    SPU_CATEGORY_REQUEST_INVALID(30120, "商品分类关联参数不合法", 400),

    SPU_CATEGORY_PLATFORM_REQUIRED(30121, "商品必须关联且仅关联一个平台分类", 400),

    SPU_CATEGORY_LOCKED_ON_SHELF(30122, "上架中商品不允许变更分类", 409),

    SPU_CATEGORY_NOT_FOUND(30123, "分类不存在或不属于当前店铺", 404),

    SPU_CATEGORY_TYPE_INVALID(30124, "分类类型与关联要求不符", 400),

    SPU_CATEGORY_STATUS_INVALID(30125, "分类未启用，不能关联", 400),

    SPU_CATEGORY_DUPLICATED(30126, "分类关联重复", 409),

    SPU_STATUS_INVALID(30130, "商品状态不合法", 400),

    SPU_STATUS_TRANSITION_INVALID(30131, "商品状态转换不允许", 409),

    SPU_FIELD_LOCKED_ON_SHELF(30132, "上架中商品不允许修改该字段", 409),

    SPU_DELETE_NOT_ALLOWED(30133, "上架中商品不允许删除，请先下架", 409),

    SPU_PUBLISH_CHECK_FAILED(30134, "商品发布校验未通过", 409),
    ;

    private final Integer code;

    private final String message;

    private final int httpStatus;

    SpuErrorCode(Integer code, String message, int httpStatus) {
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
