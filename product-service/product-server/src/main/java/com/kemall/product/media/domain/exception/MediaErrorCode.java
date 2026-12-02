package com.kemall.product.media.domain.exception;

import com.kemall.common.contract.error.ErrorCode;

/**
 * 媒体子域错误码（商品服务 30000 段：媒体 3009x）。
 */
public enum MediaErrorCode implements ErrorCode {

    MEDIA_SCOPE_REQUIRED(30090, "必须在店铺空间维护商品媒体", 403),

    MEDIA_REQUEST_INVALID(30091, "媒体操作参数不合法", 400),

    MEDIA_NOT_FOUND(30092, "媒体不存在", 404),

    MEDIA_SPU_NOT_FOUND(30093, "商品不存在", 404),

    MEDIA_TYPE_INVALID(30094, "媒体类型不合法", 400),

    MEDIA_USAGE_INVALID(30095, "媒体用途不合法", 400),

    MEDIA_SKU_NOT_FOUND(30096, "SKU 不存在或不属于该商品", 404),

    MEDIA_URL_INVALID(30097, "媒体 URL 不合法", 400),

    MEDIA_MAIN_IMAGE_DUPLICATED(30098, "商品主图冲突", 409),

    MEDIA_MAIN_IMAGE_TYPE_INVALID(30099, "主图必须是图片", 400),
    ;

    private final Integer code;

    private final String message;

    private final int httpStatus;

    MediaErrorCode(Integer code, String message, int httpStatus) {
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
