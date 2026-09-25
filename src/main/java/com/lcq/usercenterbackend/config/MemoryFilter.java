package com.lcq.usercenterbackend.config;

import com.lcq.usercenterbackend.config.session.SessionStoreConditions;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.session.MapSession;
import org.springframework.session.SessionRepository;
import org.springframework.session.web.http.SessionRepositoryFilter;

/** 内存模式下的会话过滤器 Bean，容器注册见 {@link SessionStoreConfig}。 */
@Configuration
@Conditional(SessionStoreConditions.OnMemoryStore.class)
public class MemoryFilter {

    @Bean("sessionRepositoryFilter")
    public SessionRepositoryFilter<MapSession> sessionRepositoryFilter(
            SessionRepository<MapSession> memorySessionRepository) {
        return new SessionRepositoryFilter<>(memorySessionRepository);
    }
}
