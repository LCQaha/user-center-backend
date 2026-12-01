package com.lcq.usercenterbackend.config;

import com.lcq.usercenterbackend.security.RestAccessDeniedHandler;
import com.lcq.usercenterbackend.security.RestAuthenticationEntryPoint;
import com.lcq.usercenterbackend.security.SecurityErrorResponseWriter;
import com.lcq.usercenterbackend.security.SessionAccessFilter;
import com.lcq.usercenterbackend.security.UserSessionService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.SecurityContextPersistenceFilter;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.session.web.http.CookieSerializer;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;

/** 项目统一的登录态、URL 权限和 CSRF 配置。 */
@Configuration
public class SecurityConfig {

    private static final String[] PUBLIC_API = {
            "/login/account",
            "/register",
            "/register/email-code",
            "/password/forgot/email-code",
            "/password/forgot/reset",
            "/auth/csrf"
    };

    private final RestAuthenticationEntryPoint authenticationEntryPoint;
    private final RestAccessDeniedHandler accessDeniedHandler;

    public SecurityConfig(RestAuthenticationEntryPoint authenticationEntryPoint,
                          RestAccessDeniedHandler accessDeniedHandler) {
        this.authenticationEntryPoint = authenticationEntryPoint;
        this.accessDeniedHandler = accessDeniedHandler;
    }

    @Bean
    public CsrfTokenRepository csrfTokenRepository() {
        // 使用 Spring Security 原生的服务端 Session Token 仓库。
        return new HttpSessionCsrfTokenRepository();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            CsrfTokenRepository csrfTokenRepository,
            UserSessionService sessions, SecurityErrorResponseWriter errors, CookieSerializer cookies) throws Exception {
        http.addFilterBefore(new SessionAccessFilter(sessions, errors, cookies), SecurityContextPersistenceFilter.class)
                .csrf(csrf -> csrf
                        // 所有写请求（包括登录、注册）统一校验 CSRF Token。
                        .csrfTokenRepository(csrfTokenRepository))
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED)
                        .sessionFixation().changeSessionId())
                .authorizeRequests(authorize -> authorize
                        .antMatchers(PUBLIC_API).permitAll()
                        // 超级管理员拥有普通管理员接口的访问权。
                        .antMatchers("/admin/**")
                        .hasAnyRole("ADMIN", "SUPER_ADMIN")
                        // 后端不再依赖 /api 命名空间；除公开端点外默认都要求登录。
                        .anyRequest().authenticated())
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .requestCache().disable()
                .formLogin().disable()
                .httpBasic().disable()
                .logout().disable();

        return http.build();
    }
}
