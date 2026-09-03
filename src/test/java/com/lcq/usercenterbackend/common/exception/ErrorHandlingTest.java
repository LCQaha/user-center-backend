package com.lcq.usercenterbackend.common.exception;

import com.lcq.usercenterbackend.common.BaseResponse;
import com.lcq.usercenterbackend.common.error.CommonErrorCodeEnum;
import com.lcq.usercenterbackend.user.error.UserErrorCodeEnum;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class ErrorHandlingTest {

    @Test
    void businessExceptionShouldBeConvertedToUnifiedResponse() {
        BusinessException exception = new BusinessException(
                UserErrorCodeEnum.ACCOUNT_ALREADY_EXISTS,
                "该账号已被注册"
        );

        ResponseEntity<BaseResponse<Void>> responseEntity =
                new GlobalExceptionHandler().handleBusinessException(exception);
        BaseResponse<Void> response = responseEntity.getBody();

        assertSame(UserErrorCodeEnum.ACCOUNT_ALREADY_EXISTS, exception.getErrorCode());
        assertEquals(HttpStatus.OK, responseEntity.getStatusCode());
        assertEquals("A0111", exception.getCode());
        assertEquals("A0111", response.getCode());
        assertEquals("该账号已被注册", response.getMessage());
        assertNull(response.getData());
    }

    @Test
    void authenticationBusinessExceptionShouldUseHttpStatus() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();

        assertEquals(
                HttpStatus.UNAUTHORIZED,
                handler.handleBusinessException(
                        new BusinessException(UserErrorCodeEnum.NOT_LOGGED_IN))
                        .getStatusCode()
        );
        assertEquals(
                HttpStatus.FORBIDDEN,
                handler.handleBusinessException(
                        new BusinessException(UserErrorCodeEnum.ACCOUNT_DISABLED))
                        .getStatusCode()
        );
    }

    @Test
    void successResponseShouldUseCommonSuccessCode() {
        BaseResponse<Long> response = BaseResponse.success(1L);

        assertEquals(CommonErrorCodeEnum.SUCCESS.getCode(), response.getCode());
        assertEquals(CommonErrorCodeEnum.SUCCESS.getMessage(), response.getMessage());
        assertEquals(1L, response.getData());
    }

    @Test
    void deleteConfirmationErrorsShouldUseHttpOkWithBusinessCode() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();

        // 注销确认失败属于业务校验错误：HTTP 200 + 业务码，前端按 body code 提示。
        assertEquals(
                HttpStatus.OK,
                handler.handleBusinessException(
                        new BusinessException(UserErrorCodeEnum.DELETE_CONFIRMATION_INVALID))
                        .getStatusCode()
        );
        assertEquals(
                HttpStatus.OK,
                handler.handleBusinessException(
                        new BusinessException(UserErrorCodeEnum.DELETE_PASSWORD_INVALID))
                        .getStatusCode()
        );
        assertEquals(
                UserErrorCodeEnum.DELETE_PASSWORD_INVALID.getCode(),
                handler.handleBusinessException(
                        new BusinessException(UserErrorCodeEnum.DELETE_PASSWORD_INVALID))
                        .getBody()
                        .getCode()
        );
    }

    @Test
    void requestErrorsShouldUseDedicatedCommonCodes() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();

        assertEquals(
                CommonErrorCodeEnum.REQUEST_METHOD_ERROR.getCode(),
                handler.handleRequestMethodException().getCode()
        );
        assertEquals(
                CommonErrorCodeEnum.REQUEST_BODY_MISSING.getCode(),
                handler.handleRequestBodyException().getCode()
        );
    }
}
