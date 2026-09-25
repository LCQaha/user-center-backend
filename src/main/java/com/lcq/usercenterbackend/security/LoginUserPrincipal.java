package com.lcq.usercenterbackend.security;

import com.lcq.usercenterbackend.user.model.enums.UserRoleEnum;

import java.io.Serializable;
import java.security.Principal;

/**
 * Spring Security 保存到 HttpSession 中的最小登录用户信息。
 *
 * <p>实现 {@link Principal} 是有意为之：Spring Session 默认的索引解析器会把
 * 已认证主体的名字写入「主体名索引」，从而支持按用户名反查该用户的全部会话。
 * 启用 Redis 共享登录态后，封禁等操作正是依赖这个索引实现跨实例踢人。
 */
public class LoginUserPrincipal implements Principal, Serializable {

    private static final long serialVersionUID = 1L;

    private final Long userId;
    private final UserRoleEnum role;
    private final String userAccount;

    public LoginUserPrincipal(Long userId, UserRoleEnum role, String userAccount) {
        this.userId = userId;
        this.role = role;
        this.userAccount = userAccount;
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

    public String getUserAccount() {
        return userAccount;
    }

    /**
     * 主体名使用账号。不要改成可变字段：它是登录态索引的键，
     * 变化会导致已有的会话索引查不到。
     */
    @Override
    public String getName() {
        return userAccount;
    }
}
