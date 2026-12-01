package com.lcq.usercenterbackend.common.exception;

import com.lcq.usercenterbackend.common.BaseResponse;
import com.lcq.usercenterbackend.common.error.CommonErrorCodeEnum;
import com.lcq.usercenterbackend.mail.MailErrorCode;
import com.lcq.usercenterbackend.mail.RegistrationEmailVerificationService.SendLimitException;
import com.lcq.usercenterbackend.user.error.UserErrorCodeEnum;
import com.lcq.usercenterbackend.user.exception.AccountBannedException;
import com.lcq.usercenterbackend.user.vo.BanNoticeVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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

    @ExceptionHandler(SendLimitException.class)
    public ResponseEntity<BaseResponse<Void>> rateLimited(SendLimitException error) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, Integer.toString(error.getRetryAfterSeconds()))
                .body(BaseResponse.error(error.getErrorCode()));
    }

    @ExceptionHandler(AccountBannedException.class)
    public ResponseEntity<BaseResponse<BanNoticeVO>> handleAccountBannedException(
            AccountBannedException exception) {
        return ResponseEntity
                .status(HttpStatus.FORBIDDEN)
                .body(BaseResponse.error(
                        exception.getErrorCode(),
                        exception.getMessage(),
                        exception.getBanNotice()
                ));
    }

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<BaseResponse<Void>> handleBusinessException(
            BusinessException exception) {
        return ResponseEntity
                .status(resolveBusinessHttpStatus(exception))
                .body(BaseResponse.error(
                        exception.getErrorCode(),
                        exception.getMessage()
                ));
    }

    private HttpStatus resolveBusinessHttpStatus(BusinessException exception) {
        if (exception.getErrorCode() == MailErrorCode.UNAVAILABLE) {
            return HttpStatus.SERVICE_UNAVAILABLE;
        }
        if (exception.getErrorCode() == MailErrorCode.INVALID_CODE) {
            return HttpStatus.BAD_REQUEST;
        }
        if (exception.getErrorCode() == UserErrorCodeEnum.NOT_LOGGED_IN
                || exception.getErrorCode() == UserErrorCodeEnum.ACCOUNT_OR_PASSWORD_INVALID) {
            return HttpStatus.UNAUTHORIZED;
        }
        if (exception.getErrorCode() == UserErrorCodeEnum.ACCOUNT_DISABLED
                || exception.getErrorCode() == UserErrorCodeEnum.ACCOUNT_CANCELLED
                || exception.getErrorCode() == UserErrorCodeEnum.ACCOUNT_UNAVAILABLE
                || exception.getErrorCode() == UserErrorCodeEnum.ACCESS_DENIED
                || exception.getErrorCode() == UserErrorCodeEnum.CSRF_VALIDATION_FAILED
                || exception.getErrorCode() == UserErrorCodeEnum.ADMIN_BAN_SELF_FORBIDDEN
                || exception.getErrorCode() == UserErrorCodeEnum.ADMIN_BAN_TARGET_FORBIDDEN) {
            return HttpStatus.FORBIDDEN;
        }
        return HttpStatus.OK;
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
