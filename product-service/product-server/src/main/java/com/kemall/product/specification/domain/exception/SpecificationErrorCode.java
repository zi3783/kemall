package com.kemall.product.specification.domain.exception;

import com.kemall.common.contract.error.ErrorCode;

/**
 * 规格子域错误码（商品服务 30000 段：规格维度 3006x，规格值 3007x，规格组合 3008x）。
 */
public enum SpecificationErrorCode implements ErrorCode {

    SPEC_REQUEST_INVALID(30061, "规格操作参数不合法", 400),

    SPEC_NOT_FOUND(30062, "规格不存在", 404),

    SPEC_CODE_DUPLICATED(30063, "规格编码已存在", 409),

    SPEC_NAME_DUPLICATED(30064, "规格名称已存在", 409),

    SPEC_SPU_NOT_FOUND(30065, "商品不存在", 404),

    SPEC_SCOPE_REQUIRED(30066, "必须在店铺空间维护商品规格", 403),

    SPEC_IN_USE_BY_SKU(30067, "规格已被 SKU 使用，无法删除", 409),

    SPEC_LOCKED_ON_SHELF(30068, "上架中商品不允许增删规格维度", 409),

    SPEC_VALUE_REQUEST_INVALID(30071, "规格值操作参数不合法", 400),

    SPEC_VALUE_NOT_FOUND(30072, "规格值不存在", 404),

    SPEC_VALUE_CODE_DUPLICATED(30073, "规格值编码已存在", 409),

    SPEC_VALUE_NAME_DUPLICATED(30074, "规格值名称已存在", 409),

    SPEC_VALUE_MISMATCH(30075, "规格值不属于该规格或该商品", 400),

    SPEC_VALUE_IN_USE_BY_SKU(30076, "规格值已被 SKU 使用，无法删除", 409),

    SPEC_COMBINATION_INVALID(30081, "规格组合不合法", 400),

    SPEC_COMBINATION_LIMIT_EXCEEDED(30082, "规格组合数量超出上限", 400),

    SPEC_COMBINATION_DUPLICATED(30083, "规格组合与已有 SKU 重复", 409),

    SPEC_BINDING_INCOMPLETE(30084, "SKU 未完整绑定全部规格维度", 400),

    SPEC_BINDING_MISMATCH(30085, "SKU 规格绑定与商品规格不匹配", 400),

    SKU_NOT_FOUND(30086, "SKU 不存在", 404),
    ;

    private final Integer code;

    private final String message;

    private final int httpStatus;

    SpecificationErrorCode(Integer code, String message, int httpStatus) {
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
