package com.lcq.usercenterbackend.security.session;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.servlet.http.HttpSession;
import javax.servlet.http.HttpSessionEvent;
import javax.servlet.http.HttpSessionListener;
import java.util.ArrayList;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 单机内存登录态索引，直接持有本 JVM 内的 HttpSession 引用。
 *
 * <p>只在「未启用 Redis」或「Redis 不可用而降级」时生效。因为持有的是本实例的
 * 会话对象，所以只能踢掉当前节点的会话，多实例部署时无法跨节点生效。
 *
 * <p>同时实现 {@link HttpSessionListener}：会话被容器销毁时自动摘除索引，
 * 避免长期运行后堆积无效引用。
 */
@Slf4j
@Component
public class InMemorySessionIndex implements SessionIndex, HttpSessionListener {

    private final Map<String, Map<String, HttpSession>> sessionsByAccount =
            new ConcurrentHashMap<>();
    private final Map<String, String> accountsBySession = new ConcurrentHashMap<>();

    @Override
    public void register(String userAccount, HttpSession session) {
        if (userAccount == null || session == null) {
            return;
        }
        String sessionId = session.getId();
        String previousAccount = accountsBySession.put(sessionId, userAccount);
        if (previousAccount != null && !previousAccount.equals(userAccount)) {
            remove(previousAccount, sessionId);
        }
        sessionsByAccount
                .computeIfAbsent(userAccount, ignored -> new ConcurrentHashMap<>())
                .put(sessionId, session);
    }

    @Override
    public void expireAll(String userAccount) {
        if (userAccount == null) {
            return;
        }
        Map<String, HttpSession> sessions = sessionsByAccount.remove(userAccount);
        if (sessions == null) {
            return;
        }
        for (Map.Entry<String, HttpSession> entry : new ArrayList<>(sessions.entrySet())) {
            accountsBySession.remove(entry.getKey(), userAccount);
            HttpSession session = entry.getValue();
            if (session == null) {
                continue;
            }
            try {
                session.invalidate();
            } catch (IllegalStateException exception) {
                log.debug("Session 已失效，sessionId={}", entry.getKey());
            }
        }
    }

    @Override
    public void unregister(String sessionId) {
        if (sessionId == null) {
            return;
        }
        String account = accountsBySession.remove(sessionId);
        if (account != null) {
            remove(account, sessionId);
        }
    }

    @Override
    public void sessionDestroyed(HttpSessionEvent event) {
        unregister(event.getSession().getId());
    }

    @Override
    public String storeType() {
        return "memory";
    }

    private void remove(String userAccount, String sessionId) {
        sessionsByAccount.computeIfPresent(userAccount, (ignored, sessions) -> {
            sessions.remove(sessionId);
            return sessions.isEmpty() ? null : sessions;
        });
    }
}
