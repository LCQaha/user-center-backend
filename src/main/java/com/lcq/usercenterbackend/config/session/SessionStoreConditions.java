package com.lcq.usercenterbackend.config.session;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

/**
 * 存储类型条件判断。
 *
 * <p>{@code usercenter.session.store-type} 只有 {@code memory} 与 {@code redis}
 * 两个有效取值，因此这里把两个条件写成互补关系：任何非 {@code redis} 的取值
 * （含未配置）都归入内存模式，避免出现「两个条件都不满足导致没有任何过滤器」的
 * 情况。
 */
public final class SessionStoreConditions {

    /** 与 application.yml 中的取值保持一致。 */
    public static final String PROPERTY = "usercenter.session.store-type";

    public static final String REDIS = "redis";

    private SessionStoreConditions() {
    }

    static boolean isRedis(ConditionContext context, AnnotatedTypeMetadata metadata) {
        String value = context.getEnvironment().getProperty(PROPERTY);
        return value != null && REDIS.equalsIgnoreCase(value.trim());
    }

    /** store-type=redis 时匹配。 */
    public static class OnRedisStore implements Condition {

        @Override
        public boolean matches(ConditionContext context,
                               AnnotatedTypeMetadata metadata) {
            return isRedis(context, metadata);
        }
    }

    /** store-type 不是 redis（含未配置）时匹配，即内存模式。 */
    public static class OnMemoryStore implements Condition {

        @Override
        public boolean matches(ConditionContext context,
                               AnnotatedTypeMetadata metadata) {
            return !isRedis(context, metadata);
        }
    }
}
