package com.lcq.usercenterbackend.security.session;

import com.lcq.usercenterbackend.security.LoginUserPrincipal;
import com.lcq.usercenterbackend.security.UserSessionService;
import com.lcq.usercenterbackend.user.model.enums.UserRoleEnum;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.session.Session;
import org.springframework.session.web.http.SessionRepositoryFilter;

import javax.servlet.ServletRequest;
import javax.servlet.ServletResponse;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 验证 Redis 模式下的「踢人」能力：登录态会按账号建立主体名索引，
 * 封禁时按账号一次失效全部会话。这正是多实例部署时内存索引做不到的事。
 *
 * <p>直接用真实的 {@code SessionRepositoryFilter} 驱动请求，
 * 以便拿到真正的 Spring Session 会话（MockMvc 的请求对象不走这个过滤器）。
 *
 * <p>本机没有 Redis 时自动跳过。
 */
@SpringBootTest(properties = "usercenter.session.store-type=redis")
@EnabledIf("com.lcq.usercenterbackend.security.session.RedisAvailability#isRedisAvailable")
class RedisIndexVerificationTest {

    private static final String NAMESPACE = "usercenter:session";

    @Autowired
    private SwitchableSessionRepository sessionRepository;

    @Autowired
    private UserSessionService userSessionService;

    @Autowired
    private RedisConnectionFactory connectionFactory;

    @Test
    void loginShouldRegisterPrincipalIndexInRedis() throws Exception {
        assertFalse(sessionRepository.isMemoryOnly(), "本用例要求 Redis 可用");

        Session session = createLoggedInSession("probe-user");

        assertNotNull(findKey(NAMESPACE + ":sessions:" + session.getId()),
                "会话应已写入 Redis");
        // RedisIndexedSessionRepository 的索引键形如
        //   usercenter:session:index:<索引名>:<账号>
        assertNotNull(findKey(NAMESPACE + ":index:"
                        + RedisSessionSupport.PRINCIPAL_INDEX_NAME + ":probe-user"),
                () -> "应存在主体名索引键，实际键：" + keySet());
        assertTrue(userSessionService.storeType().contains("redis"),
                "应使用 Redis 索引实现");
    }

    @Test
    void expireAllShouldInvalidateTheUsersSessionImmediately() throws Exception {
        Session session = createLoggedInSession("banned-user");
        assertNotNull(sessionRepository.findById(session.getId()));

        userSessionService.expireAll("banned-user");

        // 即使 Redis 里的数据尚未被后台任务清理，会话也应立刻判定为过期，
        // 这样旧 Cookie 再访问时就会被视为未登录。
        Session reloaded = sessionRepository.findById(session.getId());
        assertTrue(reloaded == null || reloaded.isExpired(),
                "踢人后会话应立刻不可用");
    }

    /** 通过真实的过滤链建立会话，并写入登录上下文，模拟登录后的会话状态。 */
    private Session createLoggedInSession(final String account) throws Exception {
        SessionRepositoryFilter<Session> filter =
                new SessionRepositoryFilter<>(sessionRepository);
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        final HttpSession[] holder = new HttpSession[1];

        MockFilterChain chain = new MockFilterChain(new HttpServlet() {
            @Override
            public void service(ServletRequest req, ServletResponse res) {
                holder[0] = ((HttpServletRequest) req).getSession(true);
                holder[0].setAttribute(
                        "SPRING_SECURITY_CONTEXT", securityContext(account));
            }
        });

        filter.doFilter(request, response, chain);

        HttpSession httpSession = holder[0];
        assertNotNull(httpSession, "过滤链应创建会话");
        Session stored = sessionRepository.findById(httpSession.getId());
        assertNotNull(stored, "会话应能从 Redis 读回");
        return stored;
    }

    /** 构造与生产登录流程一致的 SecurityContext，供 Spring Session 建立索引。 */
    private SecurityContext securityContext(String account) {
        LoginUserPrincipal principal = new LoginUserPrincipal(
                1L, UserRoleEnum.USER, account);
        UsernamePasswordAuthenticationToken authentication =
                new UsernamePasswordAuthenticationToken(
                        principal,
                        null,
                        Collections.singletonList(new SimpleGrantedAuthority("ROLE_user")));
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        return context;
    }

    private String findKey(String pattern) {
        for (String key : scanKeys(pattern)) {
            return key;
        }
        return null;
    }

    private Set<String> keySet() {
        return scanKeys(NAMESPACE + "*");
    }

    private Set<String> scanKeys(String pattern) {
        try (RedisConnection connection = connectionFactory.getConnection()) {
            Set<byte[]> keys = connection.keys(pattern.getBytes(StandardCharsets.UTF_8));
            Set<String> result = new TreeSet<>();
            for (byte[] key : keys) {
                result.add(new String(key, StandardCharsets.UTF_8));
            }
            return result;
        }
    }
}
