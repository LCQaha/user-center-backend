package com.lcq.usercenterbackend.common.exception;

import com.lcq.usercenterbackend.common.BaseResponse;
import com.lcq.usercenterbackend.common.error.CommonErrorCodeEnum;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * @author lcq
 * @version 1.0
 */
@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    @ExceptionHandler(BusinessException.class)
    public BaseResponse<Void> handleBusinessException(
            BusinessException exception) {

        return BaseResponse.error(
                exception.getErrorCode(),
                exception.getMessage()
        );
    }

    /**
     * 处理 @Valid 校验失败。
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public BaseResponse<Void> handleValidationException(
            MethodArgumentNotValidException exception) {

        FieldError fieldError =
                exception.getBindingResult().getFieldError();

        String message = fieldError == null
                ? CommonErrorCodeEnum.PARAM_ERROR.getMessage()
                : fieldError.getDefaultMessage();

        return BaseResponse.error(
                CommonErrorCodeEnum.PARAM_ERROR,
                message
        );
    }

    /**
     * 处理请求方式不受支持。
     */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public BaseResponse<Void> handleRequestMethodException() {
        return BaseResponse.error(CommonErrorCodeEnum.REQUEST_METHOD_ERROR);
    }

    /**
     * 处理请求体缺失或无法读取。
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public BaseResponse<Void> handleRequestBodyException() {
        return BaseResponse.error(CommonErrorCodeEnum.REQUEST_BODY_MISSING);
    }


    /**
     * 兜底处理未知系统异常。
     */
    @ExceptionHandler(Exception.class)
    public BaseResponse<Void> handleException(
            Exception exception) {

        log.error("系统发生未处理异常", exception);

        return BaseResponse.error(CommonErrorCodeEnum.SYSTEM_ERROR);
    }
}
