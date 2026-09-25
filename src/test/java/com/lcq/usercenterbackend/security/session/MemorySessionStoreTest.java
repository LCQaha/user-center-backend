package com.lcq.usercenterbackend.security.session;

import com.lcq.usercenterbackend.config.SessionStoreProperties;
import com.lcq.usercenterbackend.security.UserSessionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.session.MapSession;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;
import org.springframework.session.web.http.SessionRepositoryFilter;

import javax.servlet.ServletRequest;
import javax.servlet.ServletResponse;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 默认（内存）配置下的端到端验证：应用不需要 Redis 也能以内存方式管理登录态，
 * 会话可以正常创建、读回与失效。
 */
@SpringBootTest
class MemorySessionStoreTest {

    @Autowired
    private SessionStoreProperties sessionStoreProperties;

    @Autowired
    private UserSessionService userSessionService;

    @Autowired
    private SessionRepository<MapSession> memorySessionRepository;

    @Test
    void defaultConfigurationShouldUseMemoryStoreWithoutRedis() {
        assertEquals("memory", sessionStoreProperties.getStoreType());
        assertEquals("memory", sessionStoreProperties.getActiveStoreType());
        assertEquals("memory", userSessionService.storeType());
    }

    @Test
    void sessionShouldBeUsableThroughMemoryRepository() throws Exception {
        SessionRepositoryFilter<MapSession> filter =
                new SessionRepositoryFilter<>(memorySessionRepository);
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        final HttpSession[] holder = new HttpSession[1];

        MockFilterChain chain = new MockFilterChain(new HttpServlet() {
            @Override
            public void service(ServletRequest req, ServletResponse res) {
                holder[0] = ((HttpServletRequest) req).getSession(true);
                holder[0].setAttribute("userId", "7");
            }
        });

        filter.doFilter(request, response, chain);

        assertNotNull(holder[0], "内存模式下应能创建会话");
        Session stored = memorySessionRepository.findById(holder[0].getId());
        assertNotNull(stored, "会话应能读回");
        assertEquals("7", stored.getAttribute("userId"));
        assertInstanceOf(MapSession.class, stored);
    }

    @Test
    void expireAllShouldInvalidateTheUsersSession() throws Exception {
        SessionRepositoryFilter<MapSession> filter =
                new SessionRepositoryFilter<>(memorySessionRepository);
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        final HttpSession[] holder = new HttpSession[1];

        MockFilterChain chain = new MockFilterChain(new HttpServlet() {
            @Override
            public void service(ServletRequest req, ServletResponse res) {
                holder[0] = ((HttpServletRequest) req).getSession(true);
            }
        });

        filter.doFilter(request, response, chain);
        assertNotNull(holder[0]);
        userSessionService.register("memory-user", holder[0]);

        userSessionService.expireAll("memory-user");

        assertNull(memorySessionRepository.findById(holder[0].getId()),
                "踢人后会话应不可用");
    }
}
