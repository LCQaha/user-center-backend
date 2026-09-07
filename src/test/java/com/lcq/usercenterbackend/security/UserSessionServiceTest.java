package com.lcq.usercenterbackend.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UserSessionServiceTest {

    @Test
    void expireAllShouldInvalidateEverySessionOwnedByUser() {
        UserSessionService service = new UserSessionService();
        MockHttpSession first = new MockHttpSession();
        MockHttpSession second = new MockHttpSession();
        MockHttpSession otherUser = new MockHttpSession();
        service.register(42L, first);
        service.register(42L, second);
        service.register(7L, otherUser);

        service.expireAll(42L);

        assertTrue(first.isInvalid());
        assertTrue(second.isInvalid());
        assertFalse(otherUser.isInvalid());
    }

    @Test
    void unregisterShouldRemoveOldSessionIdWithoutInvalidatingSession() {
        UserSessionService service = new UserSessionService();
        MockHttpSession session = new MockHttpSession();
        service.register(42L, session);

        service.unregister(session.getId());
        service.expireAll(42L);

        assertFalse(session.isInvalid());
    }
}
