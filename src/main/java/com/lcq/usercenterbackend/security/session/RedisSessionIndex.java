package com.lcq.usercenterbackend.security.session;

import lombok.extern.slf4j.Slf4j;
import org.springframework.session.Session;

import javax.servlet.http.HttpSession;
import java.time.Instant;
import java.util.Map;

/**
 * Redis 登录态索引，直接复用 Spring Session 的「主体名索引」。
 *
 * <p>登录成功后 Spring Session 会把已认证主体（{@code LoginUserPrincipal}）的名字
 * 写进会话索引，这里只需要按主体名反查该账号的全部会话，逐个置为过期，
 * 就能跨实例一次性踢掉某个用户——这正是内存索引做不到的事。
 *
 * <p>因此 {@link #register} 不需要额外写任何索引属性：
 * 索引由框架在会话写回 Redis 时自动维护。
 */
@Slf4j
public class RedisSessionIndex implements SessionIndex {

    private final SwitchableSessionRepository sessionRepository;

    public RedisSessionIndex(SwitchableSessionRepository sessionRepository) {
        this.sessionRepository = sessionRepository;
    }

    @Override
    public void register(String userAccount, HttpSession session) {
        // 索引由 Spring Session 依据会话中的登录主体自动维护，无需手工登记。
        // 保留方法是为了与内存实现共用同一套调用约定。
    }

    @Override
    public void expireAll(String userAccount) {
        if (userAccount == null) {
            return;
        }
        Map<String, Session> sessions = sessionRepository.findByIndex(
                RedisSessionSupport.PRINCIPAL_INDEX_NAME, userAccount);
        if (sessions.isEmpty()) {
            return;
        }
        int expired = 0;
        for (Session session : sessions.values()) {
            if (session == null || session.isExpired()) {
                continue;
            }
            try {
                // 立即过期：把最后访问时间提前到超出会话有效期，
                // Spring Session 自带的过期机制随后会清理数据与索引。
                session.setLastAccessedTime(
                        Instant.now()
                                .minus(session.getMaxInactiveInterval())
                                .minusSeconds(1));
                sessionRepository.save(session);
                expired++;
            } catch (RuntimeException exception) {
                log.warn("失效会话失败，account={}，sessionId={}",
                        userAccount, session.getId(), exception);
            }
        }
        log.info("已踢出账号 {} 的 {} 个登录态", userAccount, expired);
    }

    @Override
    public void unregister(String sessionId) {
        // Redis 模式下索引由 Spring Session 维护，登出时删除会话即可，
        // 无需额外清理；保留空实现是为了与内存实现保持同一套调用约定。
    }

    @Override
    public String storeType() {
        return "redis";
    }
}
