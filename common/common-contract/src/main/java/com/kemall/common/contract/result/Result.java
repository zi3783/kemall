package com.kemall.common.contract.result;

import com.kemall.common.contract.error.ErrorCode;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 统一响应结构。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Result<T> implements Serializable {

    private static final long serialVersionUID = 1L;

    public static final int SUCCESS_CODE = 200;
    public static final String SUCCESS_MSG = "success";

    private Integer code;

    private String msg;

    private T data;

    public static <T> Result<T> success() {
        return Result.<T>builder().code(SUCCESS_CODE).msg(SUCCESS_MSG).build();
    }

    public static <T> Result<T> success(T data) {
        return Result.<T>builder().code(SUCCESS_CODE).msg(SUCCESS_MSG).data(data).build();
    }

    public static <T> Result<T> fail(ErrorCode errorCode) {
        return Result.<T>builder().code(errorCode.getCode()).msg(errorCode.getMessage()).build();
    }

    public static <T> Result<T> fail(ErrorCode errorCode, T data) {
        return Result.<T>builder().code(errorCode.getCode()).msg(errorCode.getMessage()).data(data).build();
    }

    public static <T> Result<T> fail(Integer code, String msg) {
        return Result.<T>builder().code(code).msg(msg).build();
    }

    public static <T> Result<T> fail(Integer code, String msg, T data) {
        return Result.<T>builder().code(code).msg(msg).data(data).build();
    }
}
