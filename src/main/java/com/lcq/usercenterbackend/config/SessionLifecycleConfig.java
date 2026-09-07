package com.lcq.usercenterbackend.config;

import com.lcq.usercenterbackend.security.UserSessionService;
import org.springframework.boot.web.servlet.ServletListenerRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 注册 Session 生命周期监听器，及时清理单机会话索引。 */
@Configuration
public class SessionLifecycleConfig {

    @Bean
    public ServletListenerRegistrationBean<UserSessionService> userSessionListener(
            UserSessionService userSessionService) {
        return new ServletListenerRegistrationBean<>(userSessionService);
    }
}
