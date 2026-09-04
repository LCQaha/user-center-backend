package com.lcq.usercenterbackend.user.error;

import com.lcq.usercenterbackend.common.error.ErrorCode;

/**
 * 用户域错误码。
 *
 * <p>A01xx 用于注册，A02xx 用于登录和认证，A03xx 用于账号注销确认；
 * B01xx/B02xx 分别表示注册、登录过程中的系统执行错误，B03xx 用于注销执行错误。</p>
 */
public enum UserErrorCodeEnum implements ErrorCode {

    ACCOUNT_FORMAT_INVALID("A0110", "账号格式错误"),
    ACCOUNT_ALREADY_EXISTS("A0111", "账号已存在"),
    NICKNAME_EMPTY("A0120", "昵称不能为空"),
    PASSWORD_TOO_SHORT("A0121", "密码长度不能少于 8 位"),
    PASSWORD_TOO_LONG("A0122", "密码不能超过 72 个 UTF-8 字节"),
    PASSWORD_MISMATCH("A0123", "两次输入的密码不一致"),
    NICKNAME_TOO_LONG("A0124", "昵称不能超过 30 个字符"),

    NOT_LOGGED_IN("A0201", "请先登录"),
    ACCOUNT_OR_PASSWORD_INVALID("A0210", "账号或密码错误"),
    ACCOUNT_DISABLED("A0202", "账号已被禁用"),
    ACCOUNT_CANCELLED("A0203", "账号已注销"),
    ACCOUNT_UNAVAILABLE("A0204", "账号状态异常"),
    ACCESS_DENIED("A0205", "当前账号无权访问该资源"),
    CSRF_VALIDATION_FAILED("A0206", "请求安全校验失败，请重新获取安全令牌"),

    DELETE_CONFIRMATION_INVALID("A0301", "注销确认信息错误"),
    DELETE_PASSWORD_INVALID("A0310", "当前密码错误"),

    USER_SAVE_FAILED("B0101", "用户保存失败"),
    LOGIN_TIME_UPDATE_FAILED("B0201", "登录信息更新失败"),
    USER_DELETE_FAILED("B0301", "用户移除失败");

    private final String code;
    private final String message;

    UserErrorCodeEnum(String code, String message) {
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
