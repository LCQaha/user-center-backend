package com.lcq.usercenterbackend.security.session;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.session.Session;
import org.springframework.session.web.http.SessionRepositoryFilter;

import javax.servlet.http.HttpSession;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 不经过 MockMvc，直接用真实的 SessionRepositoryFilter 驱动一次请求，
 * 验证 Redis 会话确实写入了 Redis，而不是停留在内存里。
 *
 * <p>本机没有 Redis 时自动跳过。
 */
@SpringBootTest(properties = "usercenter.session.store-type=redis")
@EnabledIf("com.lcq.usercenterbackend.security.session.RedisAvailability#isRedisAvailable")
class RedisSessionFilterTest {

    @Autowired
    private SwitchableSessionRepository sessionRepository;

    @Autowired
    private RedisConnectionFactory connectionFactory;

    @Test
    void sessionCreatedThroughFilterShouldLandInRedis() throws Exception {
        assertFalse(sessionRepository.isMemoryOnly(), "本用例要求 Redis 可用");

        SessionRepositoryFilter<Session> filter =
                new SessionRepositoryFilter<>(sessionRepository);

        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        final HttpSession[] holder = new HttpSession[1];
        MockFilterChain chain = new MockFilterChain(new javax.servlet.http.HttpServlet() {
            @Override
            public void service(javax.servlet.ServletRequest req,
                                javax.servlet.ServletResponse res) {
                HttpSession session = ((javax.servlet.http.HttpServletRequest) req)
                        .getSession(true);
                session.setAttribute("userId", "77");
                holder[0] = session;
            }
        });

        filter.doFilter(request, response, chain);

        assertNotNull(holder[0], "过滤链应创建会话");
        Set<String> keys = allKeys();
        assertTrue(keys.stream().anyMatch(k -> k.contains("usercenter:session")),
                () -> "应能在 Redis 中看到会话键，实际：" + keys);

        // 用会话自身的 id 读回来，确认内容确实持久化在 Redis
        Session loaded = sessionRepository.findById(holder[0].getId());
        assertNotNull(loaded, () -> "应能从 Redis 读回会话，实际键：" + keys);
        assertTrue(loaded.getAttributeNames().contains("userId"),
                () -> "会话属性应已持久化，实际属性：" + loaded.getAttributeNames());
    }

    private Set<String> allKeys() {
        try (RedisConnection connection = connectionFactory.getConnection()) {
            Set<byte[]> keys = connection.keys("*".getBytes(StandardCharsets.UTF_8));
            Set<String> result = new TreeSet<>();
            for (byte[] key : keys) {
                result.add(new String(key, StandardCharsets.UTF_8));
            }
            return result;
        }
    }
}
