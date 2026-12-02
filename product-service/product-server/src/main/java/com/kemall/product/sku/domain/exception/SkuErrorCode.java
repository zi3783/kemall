package com.kemall.product.sku.domain.exception;

import com.kemall.common.contract.error.ErrorCode;

/**
 * SKU 子域错误码（商品服务 30000 段：SKU 3020x）。
 */
public enum SkuErrorCode implements ErrorCode {

    SKU_REQUEST_INVALID(30201, "SKU 操作参数不合法", 400),

    SKU_NOT_FOUND(30202, "SKU 不存在", 404),

    SKU_CODE_DUPLICATED(30203, "SKU 编码已存在", 409),

    SKU_SPU_NOT_FOUND(30204, "商品不存在", 404),

    SKU_BARCODE_DUPLICATED(30205, "条码已存在", 409),

    SKU_PRICE_INVALID(30206, "价格不合法", 400),

    SKU_CURRENCY_INVALID(30207, "币种格式不合法", 400),

    SKU_SPEC_DUPLICATED(30208, "SKU 规格组合重复", 409),

    SKU_SPEC_LOCKED_ON_SHELF(30209, "上架中商品不允许修改 SKU 规格", 409),

    SKU_COST_FORBIDDEN(30210, "无成本价操作权限", 403),

    SKU_DELETE_ON_SHELF(30211, "上架中商品不允许删除 SKU，请先下架", 409),

    SKU_STATUS_INVALID(30212, "SKU 状态不合法", 400),

    SKU_SCOPE_REQUIRED(30213, "必须在店铺空间维护 SKU", 403),
    ;

    private final Integer code;

    private final String message;

    private final int httpStatus;

    SkuErrorCode(Integer code, String message, int httpStatus) {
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
