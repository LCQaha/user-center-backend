package com.lcq.usercenterbackend.mail;

import com.lcq.usercenterbackend.common.exception.BusinessException;
import com.lcq.usercenterbackend.security.EmailChangedEvent;
import com.lcq.usercenterbackend.security.PasswordResetEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.mail.MailPreparationException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.util.StreamUtils;

import javax.mail.MessagingException;
import javax.mail.internet.MimeMessage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.RejectedExecutionException;

@Service
public class RegistrationMailSender {
    private static final Logger log = LoggerFactory.getLogger(RegistrationMailSender.class);
    private final ObjectProvider<JavaMailSender> smtp;
    private final MailDeliveryQueue deliveries;
    private final String from;
    private final String template;

    public RegistrationMailSender(ObjectProvider<JavaMailSender> smtp, MailDeliveryQueue deliveries,
                                  @Value("${usercenter.mail.from:}") String from,
                                  @Value("classpath:templates/registration-email.html") Resource template) throws IOException {
        this.smtp = smtp;
        this.deliveries = deliveries;
        this.from = from;
        try (InputStream in = template.getInputStream()) {
            this.template = StreamUtils.copyToString(in, StandardCharsets.UTF_8);
        }
    }

    public void requireConfigured() {
        if (from.isBlank() || smtp.getIfAvailable() == null) {
            throw new BusinessException(MailErrorCode.UNAVAILABLE);
        }
    }

    void sendCode(EmailCodePurpose purpose, String email, String code) {
        String title = purpose.action + "验证码";
        String plain = "您的" + title + "是 " + code + "，5 分钟内有效。若非本人操作，请忽略。";
        String html = template.replace("{{action}}", purpose.action).replace("{{page}}", purpose.page)
                .replace("{{code}}", code);
        sendMessage(email, "UserCenter " + title, plain, html);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void notifyPasswordReset(PasswordResetEvent event) {
        notifyChange(event.email(), "密码已重置", "您的用户中心账号密码已重置，原有登录会话已失效。");
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void notifyEmailChanged(EmailChangedEvent event) {
        notifyChange(event.previousEmail(), "绑定邮箱已更换", "您的用户中心账号已验证并绑定新邮箱。此地址已停用邮箱登录和密码找回。");
    }

    private void notifyChange(String email, String subject, String text) {
        try {
            deliveries.submit(() -> {
                requireConfigured();
                sendMessage(email, "UserCenter " + subject, text + "若非本人操作，请联系管理员。", null);
            });
        } catch (RejectedExecutionException ex) {
            log.warn("邮件队列繁忙，账户变更通知未投递");
        }
    }

    private void sendMessage(String email, String subject, String plain, String html) {
        JavaMailSender sender = smtp.getObject();
        MimeMessage message = sender.createMimeMessage();
        try {
            MimeMessageHelper helper = new MimeMessageHelper(message, html != null, StandardCharsets.UTF_8.name());
            helper.setFrom(from);
            helper.setTo(email);
            helper.setSubject(subject);
            if (html == null) {
                helper.setText(plain);
            } else {
                helper.setText(plain, html);
            }
        } catch (MessagingException ex) {
            throw new MailPreparationException("无法准备账户邮件", ex);
        }
        sender.send(message);
    }
}
