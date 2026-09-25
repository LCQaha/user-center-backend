package com.lcq.usercenterbackend.security;

/**
 * 用户权限或可用状态变化事件。
 *
 * <p>携带账号而不是用户 ID：失效登录态需要按「主体名」（即账号）反查
 * Redis 里的会话索引，用户 ID 无法用于该索引。
 */
public class UserAuthorizationChangedEvent {

    private final String userAccount;

    public UserAuthorizationChangedEvent(String userAccount) {
        this.userAccount = userAccount;
    }

    public String getUserAccount() {
        return userAccount;
    }
}
