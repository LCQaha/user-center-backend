package com.lcq.usercenterbackend.security;

import com.lcq.usercenterbackend.common.exception.BusinessException;
import com.lcq.usercenterbackend.user.error.UserErrorCodeEnum;
import com.lcq.usercenterbackend.user.mapper.UserAccountMapper;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.serializer.RedisSerializer;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import static org.springframework.security.web.context.HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY;
import static org.springframework.session.FindByIndexNameSessionRepository.PRINCIPAL_NAME_INDEX_NAME;

@Service
public class UserSessionService {

    private static final Comparator<Session> LEAST_RECENTLY_USED =
            Comparator.comparing(Session::getLastAccessedTime)
                    .thenComparing(Session::getCreationTime)
                    .thenComparing(Session::getId);

    private final FindByIndexNameSessionRepository<? extends Session> sessions;
    private final UserAccountMapper accounts;
    private final StringRedisTemplate redis;
    private final TransactionTemplate transactions;
    private final int maxSessions;
    private final String revokedPrefix;
    private final String principalIndexPrefix;
    private final RedisSerializer<Object> sessionSerializer;

    public UserSessionService(FindByIndexNameSessionRepository<? extends Session> sessions,
                              UserAccountMapper accounts, StringRedisTemplate redis, TransactionTemplate transactions,
                              @Value("${usercenter.session.max-active}") int maxSessions,
                              @Value("${spring.session.redis.namespace}") String namespace,
                              @Qualifier("springSessionDefaultRedisSerializer") RedisSerializer<Object> sessionSerializer) {
        if (maxSessions < 1) {
            throw new IllegalArgumentException("usercenter.session.max-active must be at least 1");
        }
        this.sessions = sessions;
        this.accounts = accounts;
        this.redis = redis;
        this.transactions = transactions;
        this.maxSessions = maxSessions;
        this.revokedPrefix = namespace + ":revoked:";
        this.principalIndexPrefix = namespace.trim() + ":index:" + PRINCIPAL_NAME_INDEX_NAME + ":";
        this.sessionSerializer = sessionSerializer;
    }

    @Transactional
    public void register(long userId, HttpSession current) {
        UserErrorCodeEnum error = accountError(accounts.lockSessionOwnerStatus(userId));
        if (error != null) {
            throw new BusinessException(error);
        }
        current.setAttribute(PRINCIPAL_NAME_INDEX_NAME, Long.toString(userId));
    }

    public UserErrorCodeEnum checkRequest(HttpServletRequest request) {
        // Spring Session 在 getSession(false) 时立即续期。先用请求 ID 只读查会话。
        String id = request.getRequestedSessionId();
        if (id == null) {
            return null;
        }
        Session stored = sessions.findById(id);
        if (stored == null) {
            UserErrorCodeEnum reason = revokedReason(id);
            if (reason == null) {
                // getRequestedSessionId() 的只读缓存可能早于另一个实例的主动退出。
                HttpSession cached = request.getSession(false);
                if (cached != null) {
                    cached.invalidate();
                    return UserErrorCodeEnum.NOT_LOGGED_IN;
                }
            }
            return reason;
        }
        SecurityContext context = stored.getAttribute(SPRING_SECURITY_CONTEXT_KEY);
        Authentication auth = context == null ? null : context.getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            return revokedReason(id);
        }
        if (!(auth.getPrincipal() instanceof LoginUserPrincipal)) {
            return UserErrorCodeEnum.NOT_LOGGED_IN;
        }
        Long userId = ((LoginUserPrincipal) auth.getPrincipal()).getUserId();
        if (userId == null) {
            return UserErrorCodeEnum.NOT_LOGGED_IN;
        }
        // Spring Session 把 Set 成员写成 JSON 字符串，查询时要保留相同的双引号。
        String member = new String(sessionSerializer.serialize(id), StandardCharsets.UTF_8);
        if (!Boolean.TRUE.equals(redis.opsForSet().isMember(principalIndexPrefix + userId, member))) {
            // 必须拒绝；已记录的淘汰或封禁原因只决定登录页展示的提示。
            UserErrorCodeEnum reason = revokedReason(id);
            return reason == null ? UserErrorCodeEnum.NOT_LOGGED_IN : reason;
        }
        // 与新登录共用账号行锁，两个实例不会一边裁决一边改变此账号的排名。
        return transactions.execute(status -> checkDevice(userId, stored, request));
    }

    private UserErrorCodeEnum checkDevice(long userId, Session current, HttpServletRequest request) {
        Integer accountStatus = accounts.lockSessionOwnerStatus(userId);
        String id = current.getId();
        UserErrorCodeEnum priorReason = revokedReason(id);
        if (priorReason != null) {
            return priorReason;
        }
        Map<String, ? extends Session> active = sessions.findByPrincipalName(Long.toString(userId));
        if (!active.containsKey(id)) {
            // 等待行锁期间也可能被移出。即使 Redis 中还有会话正文，也不能续期。
            return UserErrorCodeEnum.NOT_LOGGED_IN;
        }
        UserErrorCodeEnum error = accountError(accountStatus);
        if (error != null) {
            revoke(current, error);
            return error;
        }
        if (active.size() > maxSessions) {
            List<Session> ranked = new ArrayList<>(active.values());
            ranked.sort(LEAST_RECENTLY_USED);
            for (Session victim : ranked.subList(0, ranked.size() - maxSessions)) {
                revoke(victim, UserErrorCodeEnum.SESSION_DEVICE_LIMIT);
                if (id.equals(victim.getId())) {
                    error = UserErrorCodeEnum.SESSION_DEVICE_LIMIT;
                }
            }
        }
        if (error == null && request.getSession(false) == null) {
            return UserErrorCodeEnum.NOT_LOGGED_IN;
        }
        return error;
    }

    // 监听器在业务事务提交后调用，需在新事务中与登录和请求校验协调。
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void expireAll(long userId) {
        UserErrorCodeEnum reason = accountError(accounts.lockSessionOwnerStatus(userId));
        revokeAll(userId, reason == null ? UserErrorCodeEnum.NOT_LOGGED_IN : reason);
    }

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void onPasswordReset(PasswordResetEvent event) {
        // 重置事务仍持有用户行锁。Redis 撤销失败会回滚改密，旧密码登录也不能在此间登记会话。
        revokeAll(event.userId(), UserErrorCodeEnum.NOT_LOGGED_IN);
    }

    private void revokeAll(long userId, UserErrorCodeEnum reason) {
        for (Session session : sessions.findByPrincipalName(Long.toString(userId)).values()) {
            revoke(session, reason);
        }
    }

    private void revoke(Session session, UserErrorCodeEnum reason) {
        // 先保存原因。即使随后删除失败，携带旧 Cookie 的请求也会被拒绝。
        Duration ttl = session.getMaxInactiveInterval();
        if (ttl.isNegative() || ttl.isZero()) {
            ttl = Duration.ofMinutes(30);
        }
        redis.opsForValue().setIfAbsent(revokedPrefix + session.getId(), reason.name(), ttl);
        sessions.deleteById(session.getId());
    }

    private UserErrorCodeEnum revokedReason(String id) {
        String reason = redis.opsForValue().get(revokedPrefix + id);
        return reason == null ? null : UserErrorCodeEnum.valueOf(reason);
    }

    private UserErrorCodeEnum accountError(Integer status) {
        if (Integer.valueOf(0).equals(status)) {
            return null;
        }
        if (Integer.valueOf(1).equals(status)) {
            return UserErrorCodeEnum.ACCOUNT_DISABLED;
        }
        return Integer.valueOf(2).equals(status)
                ? UserErrorCodeEnum.ACCOUNT_CANCELLED : UserErrorCodeEnum.ACCOUNT_UNAVAILABLE;
    }
}
