package com.lcq.usercenterbackend.mail;

import com.lcq.usercenterbackend.common.error.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum MailErrorCode implements ErrorCode {
    INVALID_CODE("A0130", "验证码错误或已失效"),
    RATE_LIMITED("A0131", "发送次数已达限制，请稍后再试"),
    UNAVAILABLE("C0101", "邮箱验证服务暂时不可用，请稍后再试");

    private final String code;
    private final String message;
}
