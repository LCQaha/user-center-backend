package com.lcq.usercenterbackend.config;

import com.lcq.usercenterbackend.security.session.InMemorySessionIndex;
import org.springframework.boot.web.servlet.ServletListenerRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 注册 Session 生命周期监听器，及时清理单机会话索引。
 *
 * <p>注意这里注册的是内存索引，不是 Spring Session 的存储：
 * Servlet 容器销毁会话时，只有内存索引需要同步摘除引用。
 * Redis 存储的过期清理由 Spring Session 自身负责。
 */
@Configuration
public class SessionLifecycleConfig {

    @Bean
    public ServletListenerRegistrationBean<InMemorySessionIndex> userSessionListener(
            InMemorySessionIndex inMemorySessionIndex) {
        return new ServletListenerRegistrationBean<>(inMemorySessionIndex);
    }
}
