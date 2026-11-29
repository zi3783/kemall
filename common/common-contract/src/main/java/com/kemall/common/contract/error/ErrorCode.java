package com.kemall.common.contract.error;

/**
 * 统一错误码契约。
 */
public interface ErrorCode {

    Integer getCode();

    String getMessage();

    /**
     * HTTP 状态码。默认按码段推导（401xx→401、403xx→403、404xx→404、409xx→409、500xx→500），
     * 其余默认 400；服务可在枚举中覆盖。
     */
    default int httpStatus() {
        Integer code = getCode();
        if (code == null) {
            return 400;
        }
        int segment = code / 100;
        return switch (segment) {
            case 400, 401, 403, 404, 409, 429, 500 -> segment;
            default -> 400;
        };
    }
}
