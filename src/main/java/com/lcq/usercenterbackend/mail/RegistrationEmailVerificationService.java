package com.lcq.usercenterbackend.mail;

import com.lcq.usercenterbackend.common.exception.BusinessException;
import com.sun.mail.smtp.SMTPAddressFailedException;
import com.sun.mail.smtp.SMTPSendFailedException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailException;
import org.springframework.mail.MailParseException;
import org.springframework.mail.MailPreparationException;
import org.springframework.mail.MailSendException;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import javax.mail.SendFailedException;
import java.net.ConnectException;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.RejectedExecutionException;
import java.util.regex.Pattern;

@Service
public class RegistrationEmailVerificationService {
    private static final Logger log = LoggerFactory.getLogger(RegistrationEmailVerificationService.class);
    private static final DefaultRedisScript<Long> RESERVE = script("reserve");
    private static final DefaultRedisScript<Long> CONSUME = script("consume");
    private static final DefaultRedisScript<Long> CANCEL = script("cancel");
    private static final Pattern CODE = Pattern.compile("[0-9]{6}");
    private static final Pattern ISSUE_ID = Pattern.compile("[0-9a-f]{32}");

    private final StringRedisTemplate redis;
    private final RegistrationMailSender sender;
    private final MailDeliveryQueue deliveries;
    private final String namespace;
    private final byte[] secret;
    private final int globalLimit;
    private final SecureRandom random = new SecureRandom();

    public RegistrationEmailVerificationService(StringRedisTemplate redis, RegistrationMailSender sender,
            MailDeliveryQueue deliveries,
            @Value("${usercenter.mail.namespace:usercenter:mail:v1}") String namespace,
            @Value("${usercenter.mail.hmac-key:}") String secret,
            @Value("${usercenter.mail.global-limit:200}") int globalLimit) {
        this.redis = redis;
        this.sender = sender;
        this.deliveries = deliveries;
        this.namespace = namespace;
        this.secret = secret.strip().getBytes(StandardCharsets.UTF_8);
        this.globalLimit = globalLimit;
    }

    public record Issue(String issueId, int retryAfterSeconds, long expiresAt) {}

    public static final class SendLimitException extends BusinessException {
        private final int retryAfterSeconds;

        private SendLimitException(int retryAfterSeconds) {
            super(MailErrorCode.RATE_LIMITED);
            this.retryAfterSeconds = retryAfterSeconds;
        }

        public int getRetryAfterSeconds() {
            return retryAfterSeconds;
        }
    }

    public Issue issue(String address, String clientIp) {
        return issue(EmailCodePurpose.REGISTER, address, clientIp, null, null);
    }

    public Issue issueBinding(String address, String clientIp, long userId, String bindingState) {
        return issue(EmailCodePurpose.BIND, address, clientIp, userId, bindingState);
    }

    /** 不具备找回资格时仍签发相同的回执、占用相同的发码配额。 */
    public Issue issueReset(String address, String clientIp, Long userId, String resetState) {
        return issue(EmailCodePurpose.RESET, address, clientIp, userId, resetState);
    }

    private Issue issue(EmailCodePurpose purpose, String address, String clientIp, Long userId, String state) {
        String email = RegistrationEmailAddress.normalize(address);
        sender.requireConfigured();
        if (globalLimit <= 0 || clientIp == null || clientIp.isBlank()) {
            throw new BusinessException(MailErrorCode.UNAVAILABLE);
        }

        String emailId = digest("email", email);
        String mailboxId = digest("email", RegistrationEmailAddress.mailboxKey(email));
        String issueId = UUID.randomUUID().toString().replace("-", "");
        String code = String.format(Locale.ROOT, "%06d", random.nextInt(1_000_000));
        String challenge = challengeKey(purpose, emailId, userId);
        List<String> keys = List.of(challenge, namespace + ":cooldown:email:" + mailboxId,
                namespace + ":quota:email:" + mailboxId, namespace + ":quota:ip:" + digest("ip", clientIp),
                namespace + ":quota:global");
        long expiresAt = execute(RESERVE, keys, issueId, codeDigest(purpose, emailId, issueId, code, userId, state),
                String.valueOf(globalLimit));
        if (expiresAt < 0) {
            throw new SendLimitException(Math.toIntExact(-expiresAt));
        }

        if (purpose == EmailCodePurpose.RESET) {
            // 两类回执均入队，响应时间和状态均不依赖收件资格、SMTP 延迟或拒收。
            try {
                deliveries.submit(() -> {
                    if (userId != null) {
                        deliver(purpose, email, code, challenge, issueId);
                    }
                });
            } catch (RejectedExecutionException ex) {
                execute(CANCEL, List.of(challenge), issueId);
                throw new BusinessException(MailErrorCode.UNAVAILABLE);
            }
        } else {
            deliver(purpose, email, code, challenge, issueId);
        }
        return new Issue(issueId, 60, expiresAt);
    }

    private void deliver(EmailCodePurpose purpose, String email, String code, String challenge, String issueId) {
        try {
            sender.sendCode(purpose, email, code);
        } catch (MailException e) {
            // 不记录 JavaMail 的异常正文，它可能含 SMTP 地址、收件人或邮件内容。
            if (definitelyRejected(e)) {
                log.warn("SMTP 拒绝验证码邮件投递 ({})", e.getClass().getSimpleName());
                execute(CANCEL, List.of(challenge), issueId);
                throw new BusinessException(MailErrorCode.UNAVAILABLE);
            }
            // DATA 提交后超时，邮件可能已经发出。保留挑战并让客户端仍能提交该码。
            log.warn("SMTP 未确认验证码邮件投递结果 ({})", e.getClass().getSimpleName());
        }
    }

    public void consume(String address, String issueId, String code) {
        consume(EmailCodePurpose.REGISTER, address, issueId, code, null, null);
    }

    public void consumeBinding(String address, String issueId, String code, long userId, String bindingState) {
        consume(EmailCodePurpose.BIND, address, issueId, code, userId, bindingState);
    }

    public void consumeReset(String address, String issueId, String code, long userId, String resetState) {
        consume(EmailCodePurpose.RESET, address, issueId, code, userId, resetState);
    }

    private void consume(EmailCodePurpose purpose, String address, String issueId, String code, Long userId, String state) {
        String email = RegistrationEmailAddress.normalize(address);
        if (issueId == null || !ISSUE_ID.matcher(issueId).matches() || code == null || !CODE.matcher(code).matches()) {
            throw new BusinessException(MailErrorCode.INVALID_CODE);
        }
        String emailId = digest("email", email);
        long result = execute(CONSUME, List.of(challengeKey(purpose, emailId, userId)),
                issueId, codeDigest(purpose, emailId, issueId, code, userId, state));
        if (result != 1) {
            throw new BusinessException(MailErrorCode.INVALID_CODE);
        }
    }

    private String challengeKey(EmailCodePurpose purpose, String emailId, Long userId) {
        String owner = userId == null ? emailId : "user:" + userId;
        return namespace + ":otp:" + purpose.key + ":" + owner;
    }

    /** 在账号行锁释放前撤销旧绑定期间的挑战，即使随后换回原邮箱也不能再用。 */
    public void invalidateAccountCodes(long userId) {
        try {
            redis.delete(List.of(challengeKey(EmailCodePurpose.BIND, null, userId),
                    challengeKey(EmailCodePurpose.RESET, null, userId)));
        } catch (DataAccessException ex) {
            throw new BusinessException(MailErrorCode.UNAVAILABLE);
        }
    }

    private String codeDigest(EmailCodePurpose purpose, String emailId, String issueId, String code,
                              Long userId, String state) {
        if (purpose == EmailCodePurpose.REGISTER) {
            return digest("otp:register", emailId, issueId, code);
        }
        return digest("otp:" + purpose.key, emailId, issueId, code,
                userId == null ? "unavailable" : userId.toString(), state == null ? "" : state);
    }

    private static boolean definitelyRejected(MailException failure) {
        if (failure instanceof MailPreparationException || failure instanceof MailParseException
                || failure instanceof MailAuthenticationException || failure.contains(ConnectException.class)
                || failure.contains(UnknownHostException.class)) {
            return true;
        }
        if (failure instanceof MailSendException) {
            for (Exception detail : ((MailSendException) failure).getMessageExceptions()) {
                for (Throwable cause = detail; cause != null; cause = cause.getCause()) {
                    if (cause instanceof SendFailedException rejected && rejected.getInvalidAddresses() != null
                            && rejected.getInvalidAddresses().length > 0) {
                        return true;
                    }
                    int reply = 0;
                    if (cause instanceof SMTPSendFailedException smtp) reply = smtp.getReturnCode();
                    if (cause instanceof SMTPAddressFailedException rcpt) reply = rcpt.getReturnCode();
                    if (reply >= 400 && reply < 600) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private long execute(DefaultRedisScript<Long> script, List<String> keys, String... args) {
        try {
            Long result = redis.execute(script, keys, (Object[]) args);
            if (result != null) {
                return result;
            }
        } catch (DataAccessException ex) {
            log.warn("邮箱验证的 Redis 操作失败 ({})", ex.getClass().getSimpleName());
        }
        throw new BusinessException(MailErrorCode.UNAVAILABLE);
    }

    private String digest(String purpose, String... values) {
        if (secret.length < 32) {
            throw new BusinessException(MailErrorCode.UNAVAILABLE);
        }
        try {
            Mac hmac = Mac.getInstance("HmacSHA256");
            hmac.init(new SecretKeySpec(secret, "HmacSHA256"));
            hmac.update(purpose.getBytes(StandardCharsets.UTF_8));
            for (String value : values) {
                hmac.update((byte) 0);
                hmac.update(value.getBytes(StandardCharsets.UTF_8));
            }
            return HexFormat.of().formatHex(hmac.doFinal());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("无法初始化 HMAC", e);
        }
    }

    private static DefaultRedisScript<Long> script(String name) {
        DefaultRedisScript<Long> script = new DefaultRedisScript<>();
        script.setLocation(new ClassPathResource("redis/mail/" + name + ".lua"));
        script.setResultType(Long.class);
        return script;
    }
}
