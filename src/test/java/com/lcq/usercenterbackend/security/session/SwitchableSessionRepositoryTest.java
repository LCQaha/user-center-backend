package com.lcq.usercenterbackend.security.session;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.session.MapSession;
import org.springframework.session.MapSessionRepository;
import org.springframework.session.Session;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 验证「Redis 不可用时仍能以内存在内存方式启动并使用」这一关键约定。
 *
 * <p>测试环境没有 Redis，恰好覆盖降级路径；同时验证降级后
 * 会话的增删改查都落在内存仓库上，不会因为 Redis 缺席而抛异常。
 */
class SwitchableSessionRepositoryTest {

    /** 指向一个确定不可用的端口，避免依赖运行环境里是否恰好有 Redis。 */
    private static final int CLOSED_PORT = 6399;

    private LettuceConnectionFactory closedConnectionFactory() {
        LettuceConnectionFactory factory = new LettuceConnectionFactory(
                new RedisStandaloneConfiguration("127.0.0.1", CLOSED_PORT));
        factory.afterPropertiesSet();
        return factory;
    }

    private MapSessionRepository memoryRepository() {
        return new MapSessionRepository(new ConcurrentHashMap<String, Session>());
    }

    @Test
    void shouldFallBackToMemoryWhenRedisIsUnreachable() {
        LettuceConnectionFactory factory = closedConnectionFactory();
        try {
            SwitchableSessionRepository repository = new SwitchableSessionRepository(
                    factory, memoryRepository(), 1800, "test:session");

            boolean redisAvailable = repository.initialize();

            assertFalse(redisAvailable, "Redis 不可达时必须报告不可用");
            assertTrue(repository.isMemoryOnly());
            assertEquals("memory", repository.activeStoreType());
            assertNull(repository.redisIfAvailable());
        } finally {
            factory.destroy();
        }
    }

    @Test
    void sessionShouldBeUsableAfterFallingBackToMemory() {
        LettuceConnectionFactory factory = closedConnectionFactory();
        try {
            SwitchableSessionRepository repository = new SwitchableSessionRepository(
                    factory, memoryRepository(), 1800, "test:session");
            repository.initialize();

            Session created = repository.createSession();
            assertNotNull(created, "降级后仍必须能创建会话");
            created.setAttribute("userId", "42");
            repository.save(created);

            Session loaded = repository.findById(created.getId());
            assertNotNull(loaded, "降级后保存的会话必须能读回");
            assertEquals("42", loaded.getAttribute("userId"));

            repository.deleteById(created.getId());
            assertNull(repository.findById(created.getId()), "删除后不应再读到会话");
        } finally {
            factory.destroy();
        }
    }

    @Test
    void memoryFallbackShouldStillHonourConfiguredTimeout() {
        LettuceConnectionFactory factory = closedConnectionFactory();
        try {
            SwitchableSessionRepository repository = new SwitchableSessionRepository(
                    factory, memoryRepository(), 1800, "test:session");
            repository.initialize();

            Session created = repository.createSession();

            assertEquals(java.time.Duration.ofSeconds(1800),
                    created.getMaxInactiveInterval());
        } finally {
            factory.destroy();
        }
    }

    @Test
    void indexLookupShouldReturnEmptyInsteadOfFailingInMemoryMode() {
        LettuceConnectionFactory factory = closedConnectionFactory();
        try {
            SwitchableSessionRepository repository = new SwitchableSessionRepository(
                    factory, memoryRepository(), 1800, "test:session");
            repository.initialize();

            Map<String, Session> found = repository.findByIndex("principal", "42");

            assertTrue(found.isEmpty(),
                    "内存模式没有索引能力，应返回空集合而不是抛异常");
        } finally {
            factory.destroy();
        }
    }

    @Test
    void memorySessionShouldBeRecognisedAsMemoryOwned() {
        MapSession session = new MapSession();
        assertTrue(RedisSessionSupport.isMemorySession(session));
    }
}
