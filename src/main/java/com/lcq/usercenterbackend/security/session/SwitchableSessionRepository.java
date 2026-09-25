package com.lcq.usercenterbackend.security.session;

import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;
import org.springframework.session.data.redis.RedisIndexedSessionRepository;

import java.util.Map;

/**
 * 可切换的会话仓库：优先 Redis，Redis 不可用则降级为单机内存。
 *
 * <p>存在的意义是满足「Redis 不存在时应用仍然能以内存在内存方式启动」，
 * 同时不让 Spring 装配阶段出现空 Bean 或类型不匹配：
 * <ul>
 *   <li>装配期只注册这一个仓库，类型固定，{@code SessionRepositoryFilter} 可以安全绑定；</li>
 *   <li>Redis 代理实例延迟到首次真正使用时才创建；</li>
 *   <li>启动探测或任意一次 Redis 操作失败，都会永久切到内存实现，
 *       避免「时好时坏」时来回抖动。</li>
 * </ul>
 *
 * <p>内存实现用 {@link org.springframework.session.MapSessionRepository}，
 * 它会在读取过期会话时自行清理，不会无限增长。
 */
@Slf4j
public class SwitchableSessionRepository implements SessionRepository<Session> {

    private final RedisConnectionFactory connectionFactory;
    private final RedisIndexedSessionRepository redisRepository;
    private final SessionRepository<? extends Session> memoryRepository;
    private final Object lock = new Object();

    private volatile boolean memoryOnly;

    public SwitchableSessionRepository(RedisConnectionFactory connectionFactory,
                                       SessionRepository<? extends Session> memoryRepository,
                                       int defaultMaxInactiveInterval,
                                       String namespace) {
        this.connectionFactory = connectionFactory;
        this.memoryRepository = memoryRepository;
        this.redisRepository = new RedisIndexedSessionRepository(
                RedisSessionSupport.buildRedisTemplate(connectionFactory));
        this.redisRepository.setDefaultMaxInactiveInterval(defaultMaxInactiveInterval);
        this.redisRepository.setRedisKeyNamespace(namespace);
    }

    /**
     * 启动时探测 Redis：连不上就切换为内存存储。
     *
     * @return true 表示当前使用 Redis；false 表示已降级为内存
     */
    public boolean initialize() {
        try (RedisConnection connection = connectionFactory.getConnection()) {
            connection.ping();
            log.info("登录态存储：Redis 可用");
            return true;
        } catch (RuntimeException exception) {
            switchToMemory(exception);
            return false;
        }
    }

    public boolean isMemoryOnly() {
        return memoryOnly;
    }

    /** 当前实际生效的存储类型，供日志与诊断使用。 */
    public String activeStoreType() {
        return memoryOnly ? "memory" : "redis";
    }

    /** Redis 可用时返回底层仓库，否则返回 null，便于业务侧判断。 */
    public RedisIndexedSessionRepository redisIfAvailable() {
        return memoryOnly ? null : redisRepository;
    }

    @Override
    public Session createSession() {
        return delegate().createSession();
    }

    @Override
    public Session findById(String id) {
        return delegate().findById(id);
    }

    @Override
    public void save(Session session) {
        delegateFor(session).save(session);
    }

    @Override
    public void deleteById(String id) {
        delegate().deleteById(id);
    }

    /**
     * 按索引查找会话。
     *
     * <p>内存模式下退化为「无索引可查」，直接返回空集合：内存模式使用
     * {@code InMemorySessionIndex}，不依赖本方法，因此无需在此实现扫描。
     */
    @SuppressWarnings("unchecked")
    public Map<String, Session> findByIndex(String indexName, String indexValue) {
        if (memoryOnly) {
            return Map.of();
        }
        try {
            return (Map<String, Session>) (Map<?, ?>)
                    redisRepository.findByIndexNameAndIndexValue(indexName, indexValue);
        } catch (RuntimeException exception) {
            switchToMemory(exception);
            return Map.of();
        }
    }

    private SessionRepository<Session> delegate() {
        return memoryOnly ? cast(memoryRepository) : cast(redisRepository);
    }

    /** 按会话真实归属选择写回目标，避免跨实现写入导致类型错误。 */
    private SessionRepository<Session> delegateFor(Session session) {
        if (memoryOnly || RedisSessionSupport.isMemorySession(session)) {
            return cast(memoryRepository);
        }
        return cast(redisRepository);
    }

    @SuppressWarnings("unchecked")
    private static SessionRepository<Session> cast(
            SessionRepository<? extends Session> repository) {
        return (SessionRepository<Session>) repository;
    }

    private void switchToMemory(RuntimeException exception) {
        synchronized (lock) {
            if (memoryOnly) {
                return;
            }
            memoryOnly = true;
        }
        log.warn("登录态存储：Redis 不可用，已降级为单机内存 Session"
                        + "（多实例部署下会话不再共享，重启应用后会重新尝试 Redis）。原因：{}",
                exception.getMessage());
    }
}
