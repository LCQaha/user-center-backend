package com.lcq.usercenterbackend.user.error;

import com.lcq.usercenterbackend.common.error.ErrorCode;

/**
 * 用户域错误码。
 *
 * <p>A01xx 用于注册，A02xx 用于登录和认证，A03xx 用于账号注销确认；
 * A05xx/A06xx 分别用于管理员角色与封禁操作；B01xx～B06xx 表示对应业务的
 * 系统执行错误。</p>
 */
public enum UserErrorCodeEnum implements ErrorCode {

    ACCOUNT_FORMAT_INVALID("A0110", "账号格式错误"),
    ACCOUNT_ALREADY_EXISTS("A0111", "账号已存在"),
    NICKNAME_EMPTY("A0120", "昵称不能为空"),
    PASSWORD_TOO_SHORT("A0121", "密码长度不能少于 8 位"),
    PASSWORD_TOO_LONG("A0122", "密码不能超过 72 个 UTF-8 字节"),
    PASSWORD_MISMATCH("A0123", "两次输入的密码不一致"),
    NICKNAME_TOO_LONG("A0124", "昵称不能超过 30 个字符"),
    REGISTRATION_CONFLICT("A0125", "账号或邮箱已被使用"),

    NOT_LOGGED_IN("A0201", "请先登录"),
    ACCOUNT_OR_PASSWORD_INVALID("A0210", "账号或密码错误"),
    ACCOUNT_DISABLED("A0202", "账号已被禁用"),
    ACCOUNT_CANCELLED("A0203", "账号已注销"),
    ACCOUNT_UNAVAILABLE("A0204", "账号状态异常"),
    ACCESS_DENIED("A0205", "当前账号无权访问该资源"),
    CSRF_VALIDATION_FAILED("A0206", "请求安全校验失败，请重新获取安全令牌"),
    SESSION_DEVICE_LIMIT("A0207", "登录设备数已达上限，此会话已下线"),

    DELETE_CONFIRMATION_INVALID("A0301", "注销确认信息错误"),
    DELETE_PASSWORD_INVALID("A0310", "当前密码错误"),

    PROFILE_UPDATE_EMPTY("A0401", "至少提供一项要修改的资料"),
    GENDER_INVALID("A0402", "性别取值不正确"),
    AVATAR_URL_INVALID("A0403", "头像地址必须是合法的 HTTP(S) URL"),
    CURRENT_PASSWORD_INVALID("A0410", "当前密码错误"),
    PHONE_FORMAT_INVALID("A0420", "手机号格式不正确"),
    PHONE_ALREADY_BOUND("A0421", "该手机号已被其他账号绑定"),
    EMAIL_FORMAT_INVALID("A0430", "邮箱格式不正确"),
    EMAIL_ALREADY_BOUND("A0431", "该邮箱已由其他账号使用"),
    EMAIL_BINDING_UNCHANGED("A0433", "当前账号已绑定该邮箱"),
    ADMIN_ROLE_INVALID("A0501", "只能授予或撤销管理员角色"),
    ADMIN_TARGET_NOT_FOUND("A0502", "目标用户不存在"),
    ADMIN_SUPER_ROLE_IMMUTABLE("A0503", "不能修改超级管理员的角色"),
    ADMIN_SELF_ROLE_CHANGE_FORBIDDEN("A0504", "不能修改自己的角色"),
    ADMIN_TARGET_UNAVAILABLE("A0505", "只能修改正常状态账号的角色"),
    ADMIN_ROLE_UNCHANGED("A0506", "用户已经是目标角色"),
    ADMIN_BAN_SELF_FORBIDDEN("A0601", "不能封禁或解封自己的账号"),
    ADMIN_BAN_TARGET_FORBIDDEN("A0602", "无权封禁或解封该账号"),
    USER_ALREADY_BANNED("A0603", "该账号已处于封禁状态"),
    ACTIVE_BAN_NOT_FOUND("A0604", "该账号没有生效中的封禁记录"),
    BAN_END_TIME_INVALID("A0605", "封禁截止时间必须晚于当前时间"),
    ADMIN_BAN_TARGET_UNAVAILABLE("A0606", "只能封禁正常状态的账号"),

    USER_SAVE_FAILED("B0101", "用户保存失败"),
    LOGIN_TIME_UPDATE_FAILED("B0201", "登录信息更新失败"),
    USER_DELETE_FAILED("B0301", "用户移除失败"),
    PROFILE_UPDATE_FAILED("B0401", "用户资料更新失败"),
    PASSWORD_CHANGE_FAILED("B0410", "密码修改失败"),
    CONTACT_UPDATE_FAILED("B0420", "联系方式更新失败"),
    ADMIN_ROLE_UPDATE_FAILED("B0501", "用户角色更新失败"),
    USER_BAN_FAILED("B0601", "用户封禁失败"),
    USER_UNBAN_FAILED("B0602", "用户解封失败");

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
