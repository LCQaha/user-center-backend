package com.lcq.usercenterbackend.mail;

import com.lcq.usercenterbackend.common.exception.BusinessException;
import com.sun.mail.smtp.SMTPSendFailedException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.mail.MailSendException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import javax.mail.Address;
import javax.mail.SendFailedException;
import javax.mail.internet.InternetAddress;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Collections;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.never;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;

@SpringBootTest(properties = "usercenter.mail.hmac-key=" + RegistrationEmailRedisIntegrationTest.TEST_SECRET)
class RegistrationEmailRedisIntegrationTest {

    static final String TEST_SECRET = "test-only-generated-registration-key-32-bytes";
    private static final String NAMESPACE = "usercenter:mail:test:" + UUID.randomUUID();

    @DynamicPropertySource
    static void isolateCounters(DynamicPropertyRegistry properties) {
        properties.add("usercenter.mail.namespace", () -> NAMESPACE);
    }

    @Autowired
    private RegistrationEmailVerificationService verification;

    @Autowired
    private StringRedisTemplate redis;

    @MockBean
    private RegistrationMailSender sender;

    @MockBean
    private MailDeliveryQueue deliveries;

    @Test
    void everyReceiptIncludesTheRedisChallengeExpiryEvenForAnIneligibleReset() throws Exception {
        assertChallengeExpiry("register:" + emailId("expiry-register@example.invalid"),
                verification.issue("expiry-register@example.invalid", "192.0.2.14"));
        assertChallengeExpiry("bind:user:10",
                verification.issueBinding("expiry-bind@example.invalid", "192.0.2.14", 10L, "state"));
        assertChallengeExpiry("reset:user:10",
                verification.issueReset("expiry-reset@example.invalid", "192.0.2.14", 10L, "state"));
        assertChallengeExpiry("reset:" + emailId("expiry-unknown@example.invalid"),
                verification.issueReset("expiry-unknown@example.invalid", "192.0.2.14", null, null));
    }

    private void assertChallengeExpiry(String suffix, RegistrationEmailVerificationService.Issue issue) {
        String key = NAMESPACE + ":otp:" + suffix;
        Long expiresAt = redis.execute(new DefaultRedisScript<>("return redis.call('PEXPIRETIME', KEYS[1])", Long.class),
                List.of(key));
        assertEquals(Long.valueOf(issue.expiresAt()), expiresAt);
        long remainingSeconds = redis.getExpire(key, TimeUnit.SECONDS);
        assertTrue(remainingSeconds > 290 && remainingSeconds <= 300);
    }

    @Test
    void concurrentRequestsSendOneEmailAndOnlyOneRegistrationCanConsumeItsCode() throws Exception {
        String email = "race@example.invalid";
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            Callable<String> request = () -> {
                try {
                    return verification.issue(email, "192.0.2.1").issueId();
                } catch (BusinessException limited) {
                    assertEquals(MailErrorCode.RATE_LIMITED, limited.getErrorCode());
                    return null;
                }
            };
            List<Future<String>> issues = pool.invokeAll(Collections.nCopies(8, request));
            String accepted = null;
            for (Future<String> result : issues) {
                String id = result.get();
                if (id != null) {
                    assertNull(accepted, "Only one send can reserve this mailbox");
                    accepted = id;
                }
            }
            assertNotNull(accepted);
            ArgumentCaptor<String> captured = ArgumentCaptor.forClass(String.class);
            verify(sender).sendCode(eq(EmailCodePurpose.REGISTER), eq(email), captured.capture());
            String issueId = accepted;
            Callable<Boolean> submit = () -> {
                try {
                    verification.consume(email, issueId, captured.getValue());
                    return true;
                } catch (BusinessException invalid) {
                    assertEquals(MailErrorCode.INVALID_CODE, invalid.getErrorCode());
                    return false;
                }
            };
            int successes = 0;
            for (Future<Boolean> result : pool.invokeAll(Collections.nCopies(8, submit))) {
                if (result.get()) successes++;
            }
            assertEquals(1, successes);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void gmailAliasesShareSendLimitsWhileChallengesStayBoundToTheRequestedAddress() throws Exception {
        String first = "mail.box+original@gmail.com";
        String second = "mailbox+alt@googlemail.com";
        String mailboxId = emailId("mailbox@gmail.com");
        String challenge = verification.issue(first, "192.0.2.15").issueId();
        ArgumentCaptor<String> delivered = ArgumentCaptor.forClass(String.class);
        verify(sender).sendCode(eq(EmailCodePurpose.REGISTER), eq(first), delivered.capture());
        assertInvalid(() -> verification.consume(second, challenge, delivered.getValue()));
        verification.consume(first, challenge, delivered.getValue());

        assertEquals(MailErrorCode.RATE_LIMITED,
                assertThrows(BusinessException.class,
                        () -> verification.issueBinding(second, "192.0.2.16", 15L, "state")).getErrorCode());
        assertEquals("1", redis.opsForValue().get(NAMESPACE + ":quota:email:" + mailboxId));
        redis.delete(NAMESPACE + ":cooldown:email:" + mailboxId);
        verification.issueBinding(second, "192.0.2.16", 15L, "state");
        assertEquals("2", redis.opsForValue().get(NAMESPACE + ":quota:email:" + mailboxId));
    }

    @Test
    void changingMailboxDoesNotResetTheIpBudgetAndARejectedSendDoesNotLockTheMailbox() {
        for (int i = 0; i < 10; i++) {
            verification.issue("bucket" + i + "@example.invalid", "192.0.2.2");
        }
        String next = "different@example.invalid";
        BusinessException limited = assertThrows(BusinessException.class,
                () -> verification.issue(next, "192.0.2.2"));
        assertEquals(MailErrorCode.RATE_LIMITED, limited.getErrorCode());
        assertNotNull(verification.issue(next, "192.0.2.3").issueId());
    }

    @Test
    void smtpRecipientRejectionCancelsOnlyTheChallengeAndStillChargesTheSend() throws Exception {
        String email = "rejected@example.invalid";
        SendFailedException rejection = new SendFailedException("550 mailbox unavailable", null, null, null,
                new Address[]{new InternetAddress(email)});
        doThrow(new MailSendException(Map.of("message", rejection))).when(sender).sendCode(eq(EmailCodePurpose.REGISTER), eq(email), anyString());

        BusinessException failure = assertThrows(BusinessException.class, () -> verification.issue(email, "192.0.2.4"));
        assertEquals(MailErrorCode.UNAVAILABLE, failure.getErrorCode());
        String emailId = emailId(email);
        assertEquals(Boolean.FALSE, redis.hasKey(NAMESPACE + ":otp:register:" + emailId));
        assertEquals("1", redis.opsForValue().get(NAMESPACE + ":quota:email:" + emailId));
        BusinessException retry = assertThrows(BusinessException.class, () -> verification.issue(email, "192.0.2.4"));
        assertEquals(MailErrorCode.RATE_LIMITED, retry.getErrorCode());
    }

    @Test
    void smtpAcknowledgementTimeoutStillReturnsAUsableChallenge() throws Exception {
        String email = "timeout@example.invalid";
        SMTPSendFailedException timeout = new SMTPSendFailedException(".", -1, "No response after DATA",
                new SocketTimeoutException("Read timed out"), null, new Address[]{new InternetAddress(email)}, null);
        doThrow(new MailSendException(Map.of("message", timeout))).when(sender).sendCode(eq(EmailCodePurpose.REGISTER), eq(email), anyString());

        String issueId = verification.issue(email, "192.0.2.5").issueId();
        ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
        verify(sender).sendCode(eq(EmailCodePurpose.REGISTER), eq(email), code.capture());
        verification.consume(email, issueId, code.getValue());
    }

    @Test
    void fifthWrongCodeClosesTheChallengeWithoutExtendingItsLifetime() throws Exception {
        String email = "guesses@example.invalid";
        String challenge = NAMESPACE + ":otp:register:" + emailId(email);
        String issueId = verification.issue(email, "192.0.2.6").issueId();
        ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
        verify(sender).sendCode(eq(EmailCodePurpose.REGISTER), eq(email), code.capture());
        String wrong = code.getValue().equals("000000") ? "000001" : "000000";
        redis.expire(challenge, Duration.ofSeconds(120));
        for (int i = 1; i <= 5; i++) {
            assertEquals(MailErrorCode.INVALID_CODE, assertThrows(BusinessException.class,
                    () -> verification.consume(email, issueId, wrong)).getErrorCode());
            if (i < 5) {
                assertEquals(String.valueOf(5 - i), redis.opsForHash().get(challenge, "attemptsLeft"));
                long ttl = redis.getExpire(challenge, TimeUnit.SECONDS);
                assertTrue(ttl > 0 && ttl <= 120);
            }
        }
        assertEquals(Boolean.FALSE, redis.hasKey(challenge));
        assertEquals(MailErrorCode.INVALID_CODE, assertThrows(BusinessException.class,
                () -> verification.consume(email, issueId, code.getValue())).getErrorCode());
    }

    @Test
    void staleIssueAfterResendDoesNotSpendAttemptsOrRestartTheDailyEmailWindow() throws Exception {
        String email = "resend@example.invalid";
        String emailId = emailId(email);
        String quota = NAMESPACE + ":quota:email:" + emailId;
        String first = verification.issue(email, "192.0.2.7").issueId();
        redis.delete(NAMESPACE + ":cooldown:email:" + emailId);
        redis.expire(quota, Duration.ofSeconds(120));
        String second = verification.issue(email, "192.0.2.7").issueId();
        ArgumentCaptor<String> codes = ArgumentCaptor.forClass(String.class);
        verify(sender, times(2)).sendCode(eq(EmailCodePurpose.REGISTER), eq(email), codes.capture());

        assertNotEquals(first, second);
        assertEquals(MailErrorCode.INVALID_CODE, assertThrows(BusinessException.class,
                () -> verification.consume(email, first, codes.getAllValues().get(0))).getErrorCode());
        assertEquals("5", redis.opsForHash().get(NAMESPACE + ":otp:register:" + emailId, "attemptsLeft"));
        assertEquals("2", redis.opsForValue().get(quota));
        long ttl = redis.getExpire(quota, TimeUnit.SECONDS);
        assertTrue(ttl > 0 && ttl <= 120);
        verification.consume(email, second, codes.getAllValues().get(1));
    }

    @Test
    void bindingCodeCannotAuthorizeRegistrationOrAChangedAccount() {
        String email = "bind@example.invalid";
        String id = verification.issueBinding(email, "192.0.2.8", 10, "original").issueId();
        ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
        verify(sender).sendCode(eq(EmailCodePurpose.BIND), eq(email), code.capture());

        assertInvalid(() -> verification.consume(email, id, code.getValue()));
        assertInvalid(() -> verification.consumeBinding(email, id, code.getValue(), 11, "original"));
        assertInvalid(() -> verification.consumeBinding(email, id, code.getValue(), 10, "changed"));
        BusinessException limited = assertThrows(BusinessException.class,
                () -> verification.issueReset(email, "192.0.2.9", 10L, "original"));
        assertEquals(MailErrorCode.RATE_LIMITED, limited.getErrorCode());
        verification.consumeBinding(email, id, code.getValue(), 10, "original");
        assertInvalid(() -> verification.consumeBinding(email, id, code.getValue(), 10, "original"));
    }

    @Test
    void resetCodeIsDeliveredOffRequestAndChecksOwnerStatePurposeAndReplay() {
        String email = "reset@example.invalid";
        String id = verification.issueReset(email, "192.0.2.10", 21L, "before").issueId();
        ArgumentCaptor<Runnable> queued = ArgumentCaptor.forClass(Runnable.class);
        verify(deliveries).submit(queued.capture());
        verify(sender, never()).sendCode(any(), anyString(), anyString());
        queued.getValue().run();
        ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
        verify(sender).sendCode(eq(EmailCodePurpose.RESET), eq(email), code.capture());

        assertInvalid(() -> verification.consumeBinding(email, id, code.getValue(), 21, "before"));
        assertInvalid(() -> verification.consumeReset(email, id, code.getValue(), 22, "before"));
        assertInvalid(() -> verification.consumeReset(email, id, code.getValue(), 21, "after"));
        verification.consumeReset(email, id, code.getValue(), 21, "before");
        assertInvalid(() -> verification.consumeReset(email, id, code.getValue(), 21, "before"));
    }

    @Test
    void emailChangeInvalidatesBindingAndResetCodesEvenIfTheSameEmailIsLaterRebound() {
        long userId = 34L;
        String current = "original@example.invalid";
        String target = "target@example.invalid";
        String state = "unchanged-password|" + current;
        String bindIssue = verification.issueBinding(target, "192.0.2.17", userId, state).issueId();
        String resetIssue = verification.issueReset(current, "192.0.2.17", userId, state).issueId();
        ArgumentCaptor<Runnable> queued = ArgumentCaptor.forClass(Runnable.class);
        verify(deliveries).submit(queued.capture());
        queued.getValue().run();
        ArgumentCaptor<String> bindCode = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> resetCode = ArgumentCaptor.forClass(String.class);
        verify(sender).sendCode(eq(EmailCodePurpose.BIND), eq(target), bindCode.capture());
        verify(sender).sendCode(eq(EmailCodePurpose.RESET), eq(current), resetCode.capture());

        verification.invalidateAccountCodes(userId);
        assertInvalid(() -> verification.consumeBinding(target, bindIssue, bindCode.getValue(), userId, state));
        assertInvalid(() -> verification.consumeReset(current, resetIssue, resetCode.getValue(), userId, state));
    }

    @Test
    void ineligibleResetStillReturnsReceiptAndChargesSharedLimitsWithoutSendingMail() {
        String email = "unknown@example.invalid";
        RegistrationEmailVerificationService.Issue issue = verification.issueReset(email, "192.0.2.11", null, null);
        assertTrue(issue.issueId().matches("[0-9a-f]{32}"));
        assertEquals(60, issue.retryAfterSeconds());
        ArgumentCaptor<Runnable> queued = ArgumentCaptor.forClass(Runnable.class);
        verify(deliveries).submit(queued.capture());
        queued.getValue().run();
        verify(sender, never()).sendCode(any(), anyString(), anyString());
        BusinessException limited = assertThrows(BusinessException.class,
                () -> verification.issue(email, "192.0.2.12"));
        assertEquals(MailErrorCode.RATE_LIMITED, limited.getErrorCode());
    }

    private static void assertInvalid(Runnable action) {
        assertEquals(MailErrorCode.INVALID_CODE,
                assertThrows(BusinessException.class, action::run).getErrorCode());
    }

    private String emailId(String email) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(TEST_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(("email\0" + email).getBytes(StandardCharsets.UTF_8)));
    }
}
