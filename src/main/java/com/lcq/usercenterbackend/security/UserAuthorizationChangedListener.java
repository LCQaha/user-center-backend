package com.lcq.usercenterbackend.security;

import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** 数据库事务提交成功后再踢出目标用户，避免事务回滚却丢失登录态。 */
@Component
public class UserAuthorizationChangedListener {

    private final UserSessionService userSessionService;

    public UserAuthorizationChangedListener(UserSessionService userSessionService) {
        this.userSessionService = userSessionService;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onAuthorizationChanged(UserAuthorizationChangedEvent event) {
        userSessionService.expireAll(event.getUserAccount());
    }
}
