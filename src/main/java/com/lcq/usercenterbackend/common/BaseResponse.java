package com.lcq.usercenterbackend.common;

import com.lcq.usercenterbackend.common.error.CommonErrorCodeEnum;
import com.lcq.usercenterbackend.common.error.ErrorCode;

import java.io.Serializable;

/**
 * HTTP 接口的统一响应结构。
 */
public class BaseResponse<T> implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String code;
    private final String message;
    private final T data;

    private BaseResponse(String code, String message, T data) {
        this.code = code;
        this.message = message;
        this.data = data;
    }

    public static <T> BaseResponse<T> success(T data) {
        return new BaseResponse<>(
                CommonErrorCodeEnum.SUCCESS.getCode(),
                CommonErrorCodeEnum.SUCCESS.getMessage(),
                data
        );
    }

    public static <T> BaseResponse<T> error(ErrorCode errorCode) {
        return new BaseResponse<>(
                errorCode.getCode(),
                errorCode.getMessage(),
                null
        );
    }

    public static <T> BaseResponse<T> error(ErrorCode errorCode, String message) {
        return new BaseResponse<>(errorCode.getCode(), message, null);
    }

    public static <T> BaseResponse<T> error(
            ErrorCode errorCode, String message, T data) {
        return new BaseResponse<>(errorCode.getCode(), message, data);
    }

    public String getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }

    public T getData() {
        return data;
    }
}
