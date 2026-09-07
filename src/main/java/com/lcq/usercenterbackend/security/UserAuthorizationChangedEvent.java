package com.lcq.usercenterbackend.security;

/** 用户权限或可用状态变化事件。 */
public class UserAuthorizationChangedEvent {

    private final long userId;

    public UserAuthorizationChangedEvent(long userId) {
        this.userId = userId;
    }

    public long getUserId() {
        return userId;
    }
}
