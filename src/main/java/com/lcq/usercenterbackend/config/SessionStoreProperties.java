package com.lcq.usercenterbackend.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * 登录态存储配置，对应 application.yml 中的 {@code usercenter.session.*}。
 *
 * <p>为什么不直接用 {@code spring.session.store-type}：那是 Spring Boot 自己的
 * 枚举型开关（{@code redis}/{@code jdbc}/...），没有「内存」这个取值。
 * 因此本项目的存储选择放在自己的命名空间里，取值只有 {@code memory} 与 {@code redis}。
 */
@Component
@ConfigurationProperties(prefix = "usercenter.session")
public class SessionStoreProperties {

    /** 期望的存储类型：memory（默认）或 redis。 */
    private String storeType = "memory";

    /** 启动探测后实际生效的存储类型，用于日志与诊断。 */
    private String activeStoreType = "memory";

    /** 会话有效期，与 server.servlet.session.timeout 保持一致。 */
    private Duration timeout = Duration.ofMinutes(30);

    private final Redis redis = new Redis();

    public String getStoreType() {
        return storeType;
    }

    public void setStoreType(String storeType) {
        this.storeType = storeType;
    }

    public String getActiveStoreType() {
        return activeStoreType;
    }

    public void setActiveStoreType(String activeStoreType) {
        this.activeStoreType = activeStoreType;
    }

    /** 是否配置为使用 Redis；具体是否可用由启动探测决定。 */
    public boolean isRedisRequested() {
        return "redis".equalsIgnoreCase(storeType);
    }

    public Duration getTimeout() {
        return timeout;
    }

    public void setTimeout(Duration timeout) {
        this.timeout = timeout;
    }

    public Redis getRedis() {
        return redis;
    }

    public static class Redis {

        /** Redis 中会话键的命名空间，多环境共用同一个 Redis 时用于隔离。 */
        private String namespace = "usercenter:session";

        public String getNamespace() {
            return namespace;
        }

        public void setNamespace(String namespace) {
            this.namespace = namespace;
        }
    }
}
