package com.lcq.usercenterbackend.common.error;

/**
 * 跨业务域通用的错误码。
 */
public enum CommonErrorCodeEnum implements ErrorCode {

    SUCCESS("00000", "成功"),

    PARAM_ERROR("A0001", "请求参数错误"),
    REQUEST_METHOD_ERROR("A0002", "请求方式错误"),
    REQUEST_BODY_MISSING("A0003", "请求体不能为空"),

    SYSTEM_ERROR("B0001", "系统执行错误"),
    DATABASE_ERROR("B0002", "数据库操作失败"),

    THIRD_PARTY_ERROR("C0001", "第三方服务调用失败");

    private final String code;
    private final String message;

    CommonErrorCodeEnum(String code, String message) {
        this.code = code;
        this.message = message;
    }

    @Override
    public String getCode() {
        return code;
    }

    @Override
    public String getMessage() {
        return message;
    }
}
