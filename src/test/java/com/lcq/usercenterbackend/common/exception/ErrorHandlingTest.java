package com.lcq.usercenterbackend.common.exception;

import com.lcq.usercenterbackend.common.BaseResponse;
import com.lcq.usercenterbackend.common.error.CommonErrorCodeEnum;
import com.lcq.usercenterbackend.user.error.UserErrorCodeEnum;
import org.junit.jupiter.api.Test;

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

        BaseResponse<Void> response =
                new GlobalExceptionHandler().handleBusinessException(exception);

        assertSame(UserErrorCodeEnum.ACCOUNT_ALREADY_EXISTS, exception.getErrorCode());
        assertEquals("A0111", exception.getCode());
        assertEquals("A0111", response.getCode());
        assertEquals("该账号已被注册", response.getMessage());
        assertNull(response.getData());
    }

    @Test
    void successResponseShouldUseCommonSuccessCode() {
        BaseResponse<Long> response = BaseResponse.success(1L);

        assertEquals(CommonErrorCodeEnum.SUCCESS.getCode(), response.getCode());
        assertEquals(CommonErrorCodeEnum.SUCCESS.getMessage(), response.getMessage());
        assertEquals(1L, response.getData());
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
