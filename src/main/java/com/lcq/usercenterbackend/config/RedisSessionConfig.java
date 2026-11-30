package com.lcq.usercenterbackend.config;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectWriter;
import com.lcq.usercenterbackend.security.LoginUserPrincipal;
import com.lcq.usercenterbackend.user.model.enums.UserRoleEnum;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializer;
import org.springframework.data.redis.serializer.SerializationException;
import org.springframework.security.jackson2.SecurityJackson2Modules;

@Configuration(proxyBeanMethods = false)
public class RedisSessionConfig {

    @Bean
    public RedisSerializer<Object> springSessionDefaultRedisSerializer() {
        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModules(SecurityJackson2Modules.getModules(RedisSessionConfig.class.getClassLoader()));
        mapper.addMixIn(LoginUserPrincipal.class, PrincipalMixin.class);
        // Spring Session 按 Long 读取时间戳，按 Integer 读取空闲超时。
        mapper.addMixIn(Long.class, LongMixin.class);
        ObjectWriter writer = mapper.writerFor(Object.class);
        return new GenericJackson2JsonRedisSerializer(mapper) {
            @Override
            public byte[] serialize(Object value) throws SerializationException {
                if (value == null) {
                    return super.serialize(null);
                }
                try {
                    // 独立 Hash 值也按 Object 写入，和创建事件 Map 中的值保留相同的类型信息。
                    return writer.writeValueAsBytes(value);
                } catch (JsonProcessingException e) {
                    throw new SerializationException("Could not serialize Spring Session value as JSON", e);
                }
            }
        };
    }

    @JsonIgnoreProperties("access")
    private abstract static class PrincipalMixin {
        @JsonCreator
        PrincipalMixin(@JsonProperty("userId") Long userId, @JsonProperty("role") UserRoleEnum role) {}
    }

    @JsonTypeInfo(use = JsonTypeInfo.Id.CLASS)
    private abstract static class LongMixin {}
}
