package com.lcq.usercenterbackend.config;

import com.lcq.usercenterbackend.security.RestAccessDeniedHandler;
import com.lcq.usercenterbackend.security.RestAuthenticationEntryPoint;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;

/** 项目统一的登录态、URL 权限和 CSRF 配置。 */
@Configuration
public class SecurityConfig {

    private static final String[] PUBLIC_API = {
            "/api/login/account",
            "/api/register",
            "/api/auth/csrf"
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
            CsrfTokenRepository csrfTokenRepository) throws Exception {
        http
                .csrf(csrf -> csrf
                        // 所有写请求（包括登录、注册）统一校验 CSRF Token。
                        .csrfTokenRepository(csrfTokenRepository))
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED)
                        .sessionFixation().changeSessionId())
                .authorizeRequests(authorize -> authorize
                        .antMatchers(PUBLIC_API).permitAll()
                        // 超级管理员拥有普通管理员接口的访问权。
                        .antMatchers("/api/admin/**")
                        .hasAnyRole("ADMIN", "SUPER_ADMIN")
                        .antMatchers("/api/**").authenticated()
                        .anyRequest().permitAll())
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
