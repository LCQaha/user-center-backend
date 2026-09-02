package com.lcq.usercenterbackend.common.error;

/**
 * 所有业务域错误码都必须实现的统一协议。
 */
public interface ErrorCode {

    String getCode();

    String getMessage();
}
