package com.lcq.usercenterbackend.common.error;

import com.lcq.usercenterbackend.user.error.UserErrorCodeEnum;
import com.lcq.usercenterbackend.mail.MailErrorCode;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ErrorCodeUniquenessTest {

    @Test
    void allErrorCodesShouldBeUnique() {
        ErrorCode[][] groups = {
                CommonErrorCodeEnum.values(),
                UserErrorCodeEnum.values(),
                MailErrorCode.values()
        };
        Set<String> codes = new HashSet<>();

        for (ErrorCode[] group : groups) {
            for (ErrorCode errorCode : group) {
                assertTrue(
                        errorCode.getCode().matches("00000|[ABC][0-9]{4}"),
                        "错误码格式不正确：" + errorCode.getCode()
                );
                assertTrue(
                        codes.add(errorCode.getCode()),
                        "错误码重复：" + errorCode.getCode()
                );
            }
        }
    }
}
