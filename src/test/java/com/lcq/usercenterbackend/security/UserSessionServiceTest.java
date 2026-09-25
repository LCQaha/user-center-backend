package com.lcq.usercenterbackend.security;

import com.lcq.usercenterbackend.security.session.InMemorySessionIndex;
import com.lcq.usercenterbackend.security.session.SwitchableSessionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mock.web.MockHttpSession;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UserSessionServiceTest {

    /** 内存模式下 SwitchableSessionRepository 不存在，用 ObjectProvider 模拟该场景。 */
    private UserSessionService memoryBackedService() {
        return new UserSessionService(new InMemorySessionIndex(), providerOf(null));
    }

    private static <T> ObjectProvider<T> providerOf(T value) {
        return new ObjectProvider<T>() {
            @Override
            public T getObject(Object... args) {
                return value;
            }

            @Override
            public T getIfAvailable() {
                return value;
            }

            @Override
            public T getIfUnique() {
                return value;
            }

            @Override
            public T getObject() {
                if (value == null) {
                    throw new IllegalStateException("no bean");
                }
                return value;
            }
        };
    }

    @Test
    void expireAllShouldInvalidateEverySessionOwnedByUser() {
        UserSessionService service = memoryBackedService();
        MockHttpSession first = new MockHttpSession();
        MockHttpSession second = new MockHttpSession();
        MockHttpSession otherUser = new MockHttpSession();
        service.register("alice", first);
        service.register("alice", second);
        service.register("bob", otherUser);

        service.expireAll("alice");

        assertTrue(first.isInvalid());
        assertTrue(second.isInvalid());
        assertFalse(otherUser.isInvalid());
    }

    @Test
    void unregisterShouldRemoveOldSessionIdWithoutInvalidatingSession() {
        UserSessionService service = memoryBackedService();
        MockHttpSession session = new MockHttpSession();
        service.register("alice", session);

        service.unregister(session.getId());
        service.expireAll("alice");

        assertFalse(session.isInvalid());
    }

    @Test
    void reRegisteringSameSessionForAnotherUserShouldMoveOwnership() {
        UserSessionService service = memoryBackedService();
        MockHttpSession session = new MockHttpSession();
        service.register("alice", session);
        service.register("bob", session);

        // 已改归 bob，踢 alice 不应影响它。
        service.expireAll("alice");
        assertFalse(session.isInvalid());

        service.expireAll("bob");
        assertTrue(session.isInvalid());
    }

    @Test
    void memoryBackedServiceShouldReportMemoryStore() {
        assertEquals("memory", memoryBackedService().storeType());
    }
}
