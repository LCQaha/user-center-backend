package com.lcq.usercenterbackend.config;

import com.lcq.usercenterbackend.config.session.SessionStoreConditions;
import com.lcq.usercenterbackend.security.session.SwitchableSessionRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.session.Session;
import org.springframework.session.web.http.SessionRepositoryFilter;

/** Redis 模式下的会话过滤器 Bean，容器注册见 {@link SessionStoreConfig}。 */
@Configuration
@Conditional(SessionStoreConditions.OnRedisStore.class)
public class RedisSessionFilter {

    @Bean("sessionRepositoryFilter")
    public SessionRepositoryFilter<Session> sessionRepositoryFilter(
            SwitchableSessionRepository resilientSessionRepository) {
        return new SessionRepositoryFilter<>(resilientSessionRepository);
    }
}
