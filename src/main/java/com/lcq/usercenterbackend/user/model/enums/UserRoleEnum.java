package com.lcq.usercenterbackend.user.model.enums;

import java.util.Arrays;
import java.util.Optional;

/**
 * 用户角色。code 是数据库编码，access 是前端协议值，authority 是 Spring Security 使用的值。
 */
public enum UserRoleEnum {

    USER(0, "user"),
    ADMIN(1, "admin"),
    SUPER_ADMIN(15, "super_admin");

    private final int code;
    private final String access;

    UserRoleEnum(int code, String access) {
        this.code = code;
        this.access = access;
    }

    public int getCode() {
        return code;
    }

    public String getAccess() {
        return access;
    }

    public String getAuthority() {
        return "ROLE_" + name();
    }

    public static Optional<UserRoleEnum> fromAccess(String access) {
        return Arrays.stream(values())
                .filter(role -> role.access.equals(access))
                .findFirst();
    }

    public static Optional<UserRoleEnum> fromCode(Integer code) {
        return Arrays.stream(values())
                .filter(role -> Integer.valueOf(role.code).equals(code))
                .findFirst();
    }
}
