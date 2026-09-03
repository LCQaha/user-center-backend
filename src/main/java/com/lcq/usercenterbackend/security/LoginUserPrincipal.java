package com.lcq.usercenterbackend.security;

import com.lcq.usercenterbackend.user.model.enums.UserRoleEnum;

import java.io.Serializable;

/**
 * Spring Security 保存到 HttpSession 中的最小登录用户信息。
 */
public class LoginUserPrincipal implements Serializable {

    private static final long serialVersionUID = 1L;

    private final Long userId;
    private final UserRoleEnum role;

    public LoginUserPrincipal(Long userId, UserRoleEnum role) {
        this.userId = userId;
        this.role = role;
    }

    public Long getUserId() {
        return userId;
    }

    public UserRoleEnum getRole() {
        return role;
    }

    public String getAccess() {
        return role.getAccess();
    }
}
