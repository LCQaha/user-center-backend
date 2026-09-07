package com.lcq.usercenterbackend.security;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.servlet.http.HttpSession;
import javax.servlet.http.HttpSessionEvent;
import javax.servlet.http.HttpSessionListener;
import java.util.ArrayList;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 单机 Session 索引，用于封禁后立即失效目标用户的全部登录态。
 * 分布式部署时应替换为 Spring Session + Redis 的索引仓库。
 */
@Slf4j
@Service
public class UserSessionService implements HttpSessionListener {

    private final Map<Long, Map<String, HttpSession>> sessionsByUser =
            new ConcurrentHashMap<>();
    private final Map<String, Long> usersBySession = new ConcurrentHashMap<>();

    public void register(long userId, HttpSession session) {
        if (session == null) {
            return;
        }
        String sessionId = session.getId();
        Long previousUserId = usersBySession.put(sessionId, userId);
        if (previousUserId != null && previousUserId != userId) {
            remove(previousUserId, sessionId);
        }
        sessionsByUser
                .computeIfAbsent(userId, ignored -> new ConcurrentHashMap<>())
                .put(sessionId, session);
    }

    public void expireAll(long userId) {
        Map<String, HttpSession> sessions = sessionsByUser.remove(userId);
        if (sessions == null) {
            return;
        }
        for (Map.Entry<String, HttpSession> entry
                : new ArrayList<>(sessions.entrySet())) {
            usersBySession.remove(entry.getKey(), userId);
            try {
                entry.getValue().invalidate();
            } catch (IllegalStateException exception) {
                log.debug("Session 已失效，sessionId={}", entry.getKey());
            }
        }
    }

    public void unregister(String sessionId) {
        if (sessionId == null) {
            return;
        }
        Long userId = usersBySession.remove(sessionId);
        if (userId != null) {
            remove(userId, sessionId);
        }
    }

    @Override
    public void sessionDestroyed(HttpSessionEvent event) {
        String sessionId = event.getSession().getId();
        unregister(sessionId);
    }

    private void remove(long userId, String sessionId) {
        sessionsByUser.computeIfPresent(userId, (ignored, sessions) -> {
            sessions.remove(sessionId);
            return sessions.isEmpty() ? null : sessions;
        });
    }
}
