package com.lcq.usercenterbackend.security;

import com.lcq.usercenterbackend.security.session.InMemorySessionIndex;
import com.lcq.usercenterbackend.security.session.RedisSessionIndex;
import com.lcq.usercenterbackend.security.session.SessionIndex;
import com.lcq.usercenterbackend.security.session.SwitchableSessionRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import javax.servlet.http.HttpSession;

/**
 * 登录态统一入口，用于封禁、改权限、注销时失效目标用户的全部会话。
 *
 * <p>底层存储由 Spring Session 决定，本类只负责选出对应的索引实现：
 * <ul>
 *   <li>Redis 可用：{@link RedisSessionIndex}，借助框架的主体名索引跨实例踢人；</li>
 *   <li>未启用 Redis，或 Redis 不可用而降级：{@link InMemorySessionIndex}，只管本实例。</li>
 * </ul>
 * 业务代码只依赖本类，不感知具体存储。
 */
@Slf4j
@Service
public class UserSessionService implements SessionIndex {

    private final SessionIndex sessionIndex;

    public UserSessionService(InMemorySessionIndex inMemorySessionIndex,
                              ObjectProvider<SwitchableSessionRepository> repositoryProvider) {
        SwitchableSessionRepository repository = repositoryProvider.getIfAvailable();
        if (repository != null && !repository.isMemoryOnly()) {
            this.sessionIndex = new RedisSessionIndex(repository);
        } else {
            this.sessionIndex = inMemorySessionIndex;
        }
        log.info("登录态索引实现：{}", this.sessionIndex.storeType());
    }

    @Override
    public void register(String userAccount, HttpSession session) {
        sessionIndex.register(userAccount, session);
    }

    @Override
    public void expireAll(String userAccount) {
        sessionIndex.expireAll(userAccount);
    }

    @Override
    public void unregister(String sessionId) {
        sessionIndex.unregister(sessionId);
    }

    @Override
    public String storeType() {
        return sessionIndex.storeType();
    }
}
