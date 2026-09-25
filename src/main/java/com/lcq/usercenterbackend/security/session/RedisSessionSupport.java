package com.lcq.usercenterbackend.security.session;

import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.RedisSerializer;
import org.springframework.session.MapSession;
import org.springframework.session.Session;

/** Spring Session 存储相关的公共小工具。 */
final class RedisSessionSupport {

    /**
     * 登录态索引属性名。沿用 Spring Session 约定的主体名索引，
     * 这样 {@code RedisIndexedSessionRepository} 会自动为其维护索引。
     */
    static final String PRINCIPAL_INDEX_NAME =
            org.springframework.session.FindByIndexNameSessionRepository
                    .PRINCIPAL_NAME_INDEX_NAME;

    private RedisSessionSupport() {
    }

    /**
     * 构造 {@code RedisIndexedSessionRepository} 需要的 RedisOperations。
     *
     * <p>只设置 key 的序列化器（字符串，便于在 redis-cli 里直接排查会话键）。
     * value / hashValue 必须保持 RedisTemplate 的默认值：该仓库会在
     * {@code afterPropertiesSet} 里通过 {@code setDefaultSerializer} 注入它需要的
     * 序列化方式，而它保存的会话数据里既有 String 也有 Long，
     * 如果这里强行改成 StringRedisSerializer，写回时会抛 ClassCastException。
     */
    static RedisTemplate<Object, Object> buildRedisTemplate(
            RedisConnectionFactory connectionFactory) {
        RedisTemplate<Object, Object> template = new RedisTemplate<>();
        template.setConnectionFactory(connectionFactory);
        template.setKeySerializer(RedisSerializer.string());
        template.setHashKeySerializer(RedisSerializer.string());
        template.afterPropertiesSet();
        return template;
    }

    /** 判断会话是否来自内存实现，用于决定写回哪个底层仓库。 */
    static boolean isMemorySession(Session session) {
        return session instanceof MapSession;
    }
}
