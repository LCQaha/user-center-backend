package com.lcq.usercenterbackend.security;

import com.lcq.usercenterbackend.common.exception.BusinessException;
import com.lcq.usercenterbackend.config.RedisSessionConfig;
import com.lcq.usercenterbackend.user.error.UserErrorCodeEnum;
import com.lcq.usercenterbackend.user.mapper.UserAccountMapper;
import com.lcq.usercenterbackend.user.model.enums.UserRoleEnum;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.csrf.DefaultCsrfToken;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.MapSession;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import javax.servlet.http.HttpServletRequest;
import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.Map;

import static com.lcq.usercenterbackend.user.error.UserErrorCodeEnum.ACCOUNT_DISABLED;
import static com.lcq.usercenterbackend.user.error.UserErrorCodeEnum.NOT_LOGGED_IN;
import static com.lcq.usercenterbackend.user.error.UserErrorCodeEnum.SESSION_DEVICE_LIMIT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.web.context.HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY;
import static org.springframework.session.FindByIndexNameSessionRepository.PRINCIPAL_NAME_INDEX_NAME;

@ExtendWith(MockitoExtension.class)
class UserSessionServiceTest {

    private static final String NAMESPACE = "test:session";
    private static final Duration SESSION_TTL = Duration.ofMinutes(20);

    @Mock private FindByIndexNameSessionRepository<MapSession> sessions;
    @Mock private UserAccountMapper accounts;
    @Mock private StringRedisTemplate redis;
    @Mock private SetOperations<String, String> members;
    @Mock private ValueOperations<String, String> reasons;
    @Mock private PlatformTransactionManager transactionManager;

    private final Instant now = Instant.now();
    private UserSessionService service;

    @BeforeEach
    void setUp() {
        lenient().when(redis.opsForSet()).thenReturn(members);
        lenient().when(redis.opsForValue()).thenReturn(reasons);
        lenient().when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        service = new UserSessionService(sessions, accounts, redis,
                new TransactionTemplate(transactionManager), 2, NAMESPACE,
                new RedisSessionConfig().springSessionDefaultRedisSerializer());
    }

    @Test
    void registerIndexesTheUserWithoutTrimmingExistingDevices() {
        MockHttpSession current = new MockHttpSession();
        when(accounts.lockSessionOwnerStatus(42L)).thenReturn(0);

        service.register(42L, current);

        assertEquals("42", current.getAttribute(PRINCIPAL_NAME_INDEX_NAME));
        verify(accounts).lockSessionOwnerStatus(42L);
        verifyNoInteractions(sessions, reasons);
    }

    @Test
    void registerDoesNotPublishAPrincipalForABannedAccount() {
        MockHttpSession current = new MockHttpSession();
        when(accounts.lockSessionOwnerStatus(42L)).thenReturn(1);

        BusinessException error = assertThrows(BusinessException.class, () -> service.register(42L, current));

        assertEquals(ACCOUNT_DISABLED, error.getErrorCode());
        assertNull(current.getAttribute(PRINCIPAL_NAME_INDEX_NAME));
        verifyNoInteractions(sessions, reasons);
    }

    @Test
    void oldestCallerCannotRefreshItselfIntoTheTopTwo() {
        MapSession oldest = signedIn("oldest", 50);
        HttpServletRequest request = request("oldest");
        givenMember("oldest");
        when(sessions.findById("oldest")).thenReturn(oldest);
        when(accounts.lockSessionOwnerStatus(42L)).thenReturn(0);
        when(sessions.findByPrincipalName("42")).thenReturn(Map.of(
                "oldest", oldest, "middle", signedIn("middle", 20), "recent", signedIn("recent", 5)));

        assertEquals(SESSION_DEVICE_LIMIT, service.checkRequest(request));

        InOrder order = inOrder(accounts, sessions, reasons);
        order.verify(accounts).lockSessionOwnerStatus(42L);
        order.verify(sessions).findByPrincipalName("42");
        order.verify(reasons).setIfAbsent(reasonKey("oldest"), SESSION_DEVICE_LIMIT.name(), SESSION_TTL);
        order.verify(sessions).deleteById("oldest");
        verify(sessions, never()).deleteById("middle");
        verify(sessions, never()).deleteById("recent");
        verify(request, never()).getSession(false);
    }

    @Test
    void admittedCallerRefreshesOnlyAfterTheSurplusDevicesHaveBeenRemoved() {
        MapSession current = signedIn("current", 1);
        HttpServletRequest request = request("current");
        givenMember("current");
        when(request.getSession(false)).thenReturn(new MockHttpSession(null, "current"));
        when(sessions.findById("current")).thenReturn(current);
        when(accounts.lockSessionOwnerStatus(42L)).thenReturn(0);
        when(sessions.findByPrincipalName("42")).thenReturn(Map.of(
                "old-a", signedIn("old-a", 100), "old-b", signedIn("old-b", 90),
                "recent", signedIn("recent", 20), "current", current));

        assertNull(service.checkRequest(request));

        InOrder order = inOrder(sessions, request);
        order.verify(sessions).findByPrincipalName("42");
        order.verify(sessions).deleteById("old-a");
        order.verify(sessions).deleteById("old-b");
        order.verify(request).getSession(false);
        verify(sessions, never()).deleteById("recent");
        verify(sessions, never()).deleteById("current");
    }

    @ParameterizedTest
    @CsvSource({"1, ACCOUNT_DISABLED", "2, ACCOUNT_CANCELLED", ", ACCOUNT_UNAVAILABLE"})
    void changedAccountStatusTakesPrecedenceOverDeviceRanking(Integer status, UserErrorCodeEnum expected) {
        HttpServletRequest request = request("current");
        MapSession current = signedIn("current", 5);
        givenMember("current");
        when(sessions.findById("current")).thenReturn(current);
        when(sessions.findByPrincipalName("42")).thenReturn(Map.of("current", current));
        when(accounts.lockSessionOwnerStatus(42L)).thenReturn(status);

        assertEquals(expected, service.checkRequest(request));

        verify(reasons).setIfAbsent(reasonKey("current"), expected.name(), SESSION_TTL);
        verify(sessions).deleteById("current");
        verify(request, never()).getSession(false);
    }

    @Test
    void missingSessionCanStillExplainAPreviousRevocation() {
        HttpServletRequest request = request("removed");
        when(reasons.get(reasonKey("removed"))).thenReturn(SESSION_DEVICE_LIMIT.name());

        assertEquals(SESSION_DEVICE_LIMIT, service.checkRequest(request));

        verifyNoInteractions(accounts);
        verify(request, never()).getSession(false);
    }

    @Test
    void revocationRecordedWhileWaitingForTheLockWinsEvenIfSessionDataRemains() {
        HttpServletRequest request = request("partially-revoked");
        MapSession stored = signedIn("partially-revoked", 5);
        givenMember("partially-revoked");
        when(sessions.findById("partially-revoked")).thenReturn(stored);
        when(accounts.lockSessionOwnerStatus(42L)).thenReturn(1);
        when(reasons.get(reasonKey("partially-revoked"))).thenReturn(SESSION_DEVICE_LIMIT.name());

        assertEquals(SESSION_DEVICE_LIMIT, service.checkRequest(request));

        InOrder order = inOrder(accounts, reasons);
        order.verify(accounts).lockSessionOwnerStatus(42L);
        order.verify(reasons).get(reasonKey("partially-revoked"));
        verify(request, never()).getSession(false);
    }

    @Test
    void concurrentLogoutInvalidatesTheRequestsStaleCachedSession() {
        HttpServletRequest request = request("logged-out");
        MockHttpSession cached = new MockHttpSession(null, "logged-out");
        when(request.getSession(false)).thenReturn(cached);

        assertEquals(NOT_LOGGED_IN, service.checkRequest(request));

        assertTrue(cached.isInvalid());
        verify(sessions).findById("logged-out");
        verifyNoInteractions(accounts);
    }

    @Test
    void anonymousAndUnknownSessionsWithoutAReasonUseTheNormalAuthenticationFlow() {
        MapSession anonymous = new MapSession("anonymous");
        anonymous.setAttribute(HttpSessionCsrfTokenRepository.class.getName() + ".CSRF_TOKEN",
                new DefaultCsrfToken("X-CSRF-TOKEN", "_csrf", "test-token"));
        when(sessions.findById("anonymous")).thenReturn(anonymous);

        assertNull(service.checkRequest(request("anonymous")));
        assertNull(service.checkRequest(request("unknown")));

        verifyNoInteractions(accounts, members, transactionManager);
        verify(sessions, never()).deleteById(anyString());
    }

    @ParameterizedTest
    @CsvSource({"0", "1"})
    void membershipLostWhileWaitingForTheLockReturnsNotLoggedInEvenIfTheSessionIsStillReadable(int status) {
        HttpServletRequest request = request("gone");
        givenMember("gone");
        when(sessions.findById("gone")).thenReturn(signedIn("gone", 5));
        when(accounts.lockSessionOwnerStatus(42L)).thenReturn(status);
        when(sessions.findByPrincipalName("42")).thenReturn(Map.of());

        assertEquals(NOT_LOGGED_IN, service.checkRequest(request));

        verify(request, never()).getSession(false);
        verify(sessions).findById("gone");
        verify(sessions, never()).deleteById(anyString());
        verify(reasons).get(reasonKey("gone"));
        verifyNoMoreInteractions(reasons);
    }

    @ParameterizedTest
    @CsvSource({", NOT_LOGGED_IN", "SESSION_DEVICE_LIMIT, SESSION_DEVICE_LIMIT"})
    void missingIndexDeniesALiveSessionUsingOnlyThePreviouslyRecordedReason(
            String recordedReason, UserErrorCodeEnum expected) {
        HttpServletRequest request = request("unindexed");
        when(sessions.findById("unindexed")).thenReturn(signedIn("unindexed", 5));
        when(reasons.get(reasonKey("unindexed"))).thenReturn(recordedReason);

        assertEquals(expected, service.checkRequest(request));

        verify(members).isMember(indexKey("42"), "\"unindexed\"");
        verify(sessions).findById("unindexed");
        verify(request).getRequestedSessionId();
        verify(reasons).get(reasonKey("unindexed"));
        verifyNoMoreInteractions(sessions, members, request, reasons);
        verifyNoInteractions(accounts, transactionManager);
    }

    @Test
    void sessionInAnotherUsersIndexCannotOverrideTheAuthenticatedPrincipal() {
        HttpServletRequest request = request("foreign");
        MapSession stored = signedIn("foreign", 5);
        stored.setAttribute(PRINCIPAL_NAME_INDEX_NAME, "7");
        when(sessions.findById("foreign")).thenReturn(stored);
        when(members.isMember(anyString(), eq("\"foreign\"")))
                .thenAnswer(call -> indexKey("7").equals(call.getArgument(0)));

        assertEquals(NOT_LOGGED_IN, service.checkRequest(request));

        verify(members).isMember(indexKey("42"), "\"foreign\"");
        verifyNoMoreInteractions(members);
        verify(request, never()).getSession(false);
        verify(reasons).get(reasonKey("foreign"));
        verifyNoMoreInteractions(reasons);
        verifyNoInteractions(accounts, transactionManager);
    }

    @Test
    void authenticatedUnknownPrincipalCannotTakeTheAnonymousCsrfPath() {
        MapSession stored = new MapSession("unknown-principal");
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new UsernamePasswordAuthenticationToken(
                "legacy-principal", null, Collections.emptyList()));
        stored.setAttribute(SPRING_SECURITY_CONTEXT_KEY, context);
        when(sessions.findById(stored.getId())).thenReturn(stored);

        assertEquals(NOT_LOGGED_IN, service.checkRequest(request(stored.getId())));

        verifyNoInteractions(reasons, accounts, members, transactionManager);
    }

    @Test
    void expireAllRecordsTheBanReasonForEachSessionBelongingToThatUser() {
        when(accounts.lockSessionOwnerStatus(42L)).thenReturn(1);
        when(sessions.findByPrincipalName("42")).thenReturn(Map.of(
                "phone", signedIn("phone", 90), "laptop", signedIn("laptop", 1)));

        service.expireAll(42L);

        verify(reasons).setIfAbsent(reasonKey("phone"), ACCOUNT_DISABLED.name(), SESSION_TTL);
        verify(reasons).setIfAbsent(reasonKey("laptop"), ACCOUNT_DISABLED.name(), SESSION_TTL);
        verify(sessions).deleteById("phone");
        verify(sessions).deleteById("laptop");
    }

    private String reasonKey(String id) {
        return NAMESPACE + ":revoked:" + id;
    }

    private String indexKey(String userId) {
        return NAMESPACE + ":index:" + PRINCIPAL_NAME_INDEX_NAME + ":" + userId;
    }

    private void givenMember(String id) {
        when(members.isMember(indexKey("42"), "\"" + id + "\"")).thenReturn(true);
    }

    private HttpServletRequest request(String id) {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getRequestedSessionId()).thenReturn(id);
        return request;
    }

    private MapSession signedIn(String id, long secondsSinceLastAccess) {
        MapSession session = new MapSession(id);
        session.setCreationTime(now.minusSeconds(180));
        session.setLastAccessedTime(now.minusSeconds(secondsSinceLastAccess));
        session.setMaxInactiveInterval(SESSION_TTL);
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new UsernamePasswordAuthenticationToken(
                new LoginUserPrincipal(42L, UserRoleEnum.USER), null, Collections.emptyList()));
        session.setAttribute(SPRING_SECURITY_CONTEXT_KEY, context);
        return session;
    }
}
