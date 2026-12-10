package com.kemall.inventory.stock.domain.exception;

import com.kemall.common.contract.error.ErrorCode;

/**
 * 库存子域错误码（库存服务 44000 段：stock 4403x）。
 */
public enum StockErrorCode implements ErrorCode {

    STOCK_QTY_INVALID(44031, "库存数量不合法", 400),

    STOCK_NOT_FOUND(44032, "库存不存在", 404),

    STOCK_ALREADY_INITIALIZED(44033, "库存已初始化", 409),

    STOCK_AVAILABLE_INSUFFICIENT(44034, "可用库存不足", 409),

    STOCK_CONCURRENT_MODIFIED(44035, "库存已被修改，请重试", 409),

    STOCK_WAREHOUSE_MISMATCH(44036, "仓库归属与库存归属不一致", 400),

    STOCK_SKU_INVALID(44037, "SKU 不存在或无权操作", 400),

    STOCK_SKU_BATCH_TOO_LARGE(44038, "SKU 批量数量超过上限", 400),

    STOCK_SHOP_UNAVAILABLE(44039, "店铺不存在、已停用或与租户归属不匹配", 403),

    STOCK_SHOP_STOCK_MISMATCH(44040, "库存归属与下单店铺不匹配", 403),
    ;

    private final Integer code;

    private final String message;

    private final int httpStatus;

    StockErrorCode(Integer code, String message, int httpStatus) {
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
