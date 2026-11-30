package com.lcq.usercenterbackend.config;

import com.lcq.usercenterbackend.security.LoginUserPrincipal;
import com.lcq.usercenterbackend.user.model.enums.UserRoleEnum;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.redis.serializer.RedisSerializer;
import org.springframework.data.redis.serializer.SerializationException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.web.authentication.WebAuthenticationDetails;
import org.springframework.security.web.csrf.DefaultCsrfToken;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@SpringJUnitConfig(RedisSessionConfig.class)
class RedisSessionConfigTest {

    @Autowired
    @Qualifier("springSessionDefaultRedisSerializer")
    private RedisSerializer<Object> serializer;

    private Object roundTrip(Object value) {
        return serializer.deserialize(serializer.serialize(value));
    }

    @Test
    void shouldPreserveNumericTypesInSessionHashFieldsAndCreatedEvent() {
        // Small timestamps would otherwise fit in an Integer when JSON is read without its Java type.
        Map<String, Object> delta = new HashMap<>();
        delta.put("creationTime", 3L);
        delta.put("lastAccessedTime", 7L);
        delta.put("maxInactiveInterval", 1800);

        assertAll(
                () -> assertEquals(3L, roundTrip(3L)),
                () -> assertEquals(1800, roundTrip(1800)),
                () -> assertEquals(delta, roundTrip(delta)));
    }

    @Test
    void shouldRoundTripStringIndexMembersAndUseEmptyBytesForNull() {
        assertEquals("session-member", roundTrip("session-member"));
        assertArrayEquals(new byte[0], serializer.serialize(null));
        assertNull(serializer.deserialize(new byte[0]));
    }

    @Test
    void shouldRestoreAuthenticatedPrincipalAuthoritiesAndWebDetails() {
        UserRoleEnum role = UserRoleEnum.ADMIN;
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("192.0.2.1");
        String sessionId = request.getSession(true).getId();
        LoginUserPrincipal principal = new LoginUserPrincipal(42L, role);
        UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                principal, null, Collections.singletonList(new SimpleGrantedAuthority(role.getAuthority())));
        authentication.setDetails(new WebAuthenticationDetails(request));
        SecurityContext context = new SecurityContextImpl(authentication);

        SecurityContext restored = (SecurityContext) roundTrip(context);
        UsernamePasswordAuthenticationToken token = (UsernamePasswordAuthenticationToken) restored.getAuthentication();
        LoginUserPrincipal restoredPrincipal = (LoginUserPrincipal) token.getPrincipal();
        WebAuthenticationDetails details = (WebAuthenticationDetails) token.getDetails();

        assertTrue(token.isAuthenticated());
        assertNull(token.getCredentials());
        assertEquals(42L, restoredPrincipal.getUserId());
        assertEquals(role, restoredPrincipal.getRole());
        assertEquals(Collections.singletonList(new SimpleGrantedAuthority(role.getAuthority())),
                token.getAuthorities());
        assertEquals(request.getRemoteAddr(), details.getRemoteAddress());
        assertEquals(sessionId, details.getSessionId());
    }

    @Test
    void shouldPreserveCsrfParameterHeaderAndToken() {
        DefaultCsrfToken csrf = new DefaultCsrfToken("X-CSRF-TOKEN", "_csrf", "unit-test-token");

        DefaultCsrfToken restored = (DefaultCsrfToken) roundTrip(csrf);

        assertEquals(csrf.getHeaderName(), restored.getHeaderName());
        assertEquals(csrf.getParameterName(), restored.getParameterName());
        assertEquals(csrf.getToken(), restored.getToken());
    }

    @Test
    void shouldRejectAnUnregisteredApplicationType() {
        assertThrows(SerializationException.class, () -> roundTrip(new UnregisteredPreference()));
    }

    public static class UnregisteredPreference {
        public String theme = "light";
    }
}
