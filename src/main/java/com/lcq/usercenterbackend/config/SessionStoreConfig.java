package com.lcq.usercenterbackend.config;

import com.lcq.usercenterbackend.config.session.SessionStoreConditions;
import com.lcq.usercenterbackend.security.session.SwitchableSessionRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.session.MapSession;
import org.springframework.session.MapSessionRepository;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;
import org.springframework.web.filter.DelegatingFilterProxy;

import java.util.concurrent.ConcurrentHashMap;

/**
 * 登录态存储装配。
 *
 * <p>存储选择由 {@code usercenter.session.store-type} 决定，取值只有两个：
 * <ul>
 *   <li>{@code memory}（默认）：单机内存 Session，开发环境无需 Redis 即可启动；</li>
 *   <li>{@code redis}：Spring Session + Redis，多实例共享登录态。</li>
 * </ul>
 *
 * <p>关键约定：即使配置成 {@code redis}，只要启动时连不上 Redis，
 * 也会自动降级为内存 Session 并打印告警，而不是让应用启动失败。
 *
 * <p>注意：项目刻意不设置 Boot 自己的 {@code spring.session.store-type}
 * （它是枚举型开关，只有 redis/jdbc 等取值，没有 memory）。
 * 过滤器由 {@code SessionFilterConfig} 以 {@code sessionRepositoryFilter}
 * 为名提供，这里负责把它注册到 Servlet 容器。
 */
@Slf4j
@Configuration
public class SessionStoreConfig {

    /**
     * 会话过滤器在容器里的顺序。放在最前面，保证后续 Spring Security 过滤器链
     * 拿到的已经是 Spring Session 包装过的会话。
     */
    private static final int SESSION_FILTER_ORDER = -100;

    /**
     * Redis 模式的会话仓库。
     *
     * <p>装配后立刻探测 Redis：连不上就在运行期降级为内存实现，
     * 因此不会出现「配了 redis 但连不上就起不来」的情况。
     */
    @Bean
    @Conditional(SessionStoreConditions.OnRedisStore.class)
    public SwitchableSessionRepository resilientSessionRepository(
            RedisConnectionFactory connectionFactory,
            SessionStoreProperties properties) {
        SwitchableSessionRepository repository = new SwitchableSessionRepository(
                connectionFactory,
                newMemoryRepository(properties),
                Math.toIntExact(properties.getTimeout().getSeconds()),
                properties.getRedis().getNamespace());
        boolean redisAvailable = repository.initialize();
        properties.setActiveStoreType(redisAvailable ? "redis" : "memory");
        return repository;
    }

    /** 内存模式的会话仓库。开发环境默认走这里，不触碰 Redis。 */
    @Bean
    @Conditional(SessionStoreConditions.OnMemoryStore.class)
    public SessionRepository<MapSession> memorySessionRepository(
            SessionStoreProperties properties) {
        properties.setActiveStoreType("memory");
        return newMemoryRepository(properties);
    }

    /**
     * 把会话过滤器注册到 Servlet 容器。
     *
     * <p>用 {@link DelegatingFilterProxy} 而不是直接注册过滤器 Bean：
     * 直接注册会让过滤器被实例化两次（Bean 一份、容器一份），
     * DelegatingFilterProxy 会在运行时按名字取到 Spring 容器里的那一个。
     * 不能把注册关掉（{@code setEnabled(false)}），否则容器上根本没有这个过滤器，
     * 会话就退回 Servlet 容器自带实现。
     *
     * <p>过滤器 Bean 名与这里的目标名一致，均为 {@code sessionRepositoryFilter}。
     * Bean 方法名刻意不叫 {@code sessionRepositoryFilterRegistration}：
     * Spring Boot 的 SessionRepositoryFilterConfiguration 会用那个名字注册它自己的
     * FilterRegistrationBean，同名会导致 BeanDefinitionOverrideException。
     */
    @Bean
    public FilterRegistrationBean<DelegatingFilterProxy> sessionFilterRegistration() {
        DelegatingFilterProxy proxy = new DelegatingFilterProxy();
        proxy.setTargetBeanName("sessionRepositoryFilter");
        FilterRegistrationBean<DelegatingFilterProxy> registration =
                new FilterRegistrationBean<>(proxy);
        registration.setName("sessionRepositoryFilter");
        registration.setOrder(SESSION_FILTER_ORDER);
        return registration;
    }

    private MapSessionRepository newMemoryRepository(SessionStoreProperties properties) {
        MapSessionRepository repository =
                new MapSessionRepository(new ConcurrentHashMap<String, Session>());
        repository.setDefaultMaxInactiveInterval(
                Math.toIntExact(properties.getTimeout().getSeconds()));
        return repository;
    }
}
