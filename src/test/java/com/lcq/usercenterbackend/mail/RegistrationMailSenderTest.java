package com.lcq.usercenterbackend.mail;

import com.lcq.usercenterbackend.common.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import javax.mail.Multipart;
import javax.mail.Part;
import javax.mail.internet.InternetAddress;
import javax.mail.internet.MimeMessage;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RegistrationMailSenderTest {
    @ParameterizedTest
    @EnumSource(EmailCodePurpose.class)
    void plainTextAndHtmlNameTheOperationAndContainTheSameCode(EmailCodePurpose purpose) throws Exception {
        JavaMailSender transport = mock(JavaMailSender.class);
        MimeMessage message = new JavaMailSenderImpl().createMimeMessage();
        when(transport.createMimeMessage()).thenReturn(message);
        DefaultListableBeanFactory beans = new DefaultListableBeanFactory();
        beans.registerSingleton("smtp", transport);
        RegistrationMailSender sender = new RegistrationMailSender(beans.getBeanProvider(JavaMailSender.class), mock(MailDeliveryQueue.class),
                "UserCenter <from@example.invalid>", new ClassPathResource("templates/registration-email.html"));

        sender.requireConfigured();
        sender.sendCode(purpose, "reader@example.invalid", "000123");
        verify(transport).send(message);
        message.saveChanges();
        assertEquals("UserCenter " + purpose.action + "验证码", message.getSubject());
        assertArrayEquals(new InternetAddress[]{new InternetAddress("reader@example.invalid")}, message.getAllRecipients());
        Part body = message;
        while (!body.isMimeType("multipart/alternative")) {
            assertTrue(body.isMimeType("multipart/*"));
            body = ((Multipart) body.getContent()).getBodyPart(0);
        }
        Multipart alternative = (Multipart) body.getContent();
        assertEquals(2, alternative.getCount());
        for (int i = 0; i < 2; i++) {
            String content = (String) alternative.getBodyPart(i).getContent();
            assertTrue(content.contains(purpose.action));
            assertTrue(content.contains("000123"));
            assertTrue(content.contains("5 分钟"));
            assertFalse(content.contains("{{code}}"));
        }
    }

    @Test
    void normalizesBareAddressBeforeVerification() {
        assertEquals("user+tag@example.invalid", RegistrationEmailAddress.normalize(" USER+TAG@EXAMPLE.INVALID "));
    }

    @ParameterizedTest
    @ValueSource(strings = {"a@example.invalid,b@example.invalid", "User <a@example.invalid>", "a@example.invalid\r\n",
            "team:a@example.invalid;", "a@local"})
    void rejectsMalformedAddressesAndLists(String address) {
        assertThrows(BusinessException.class, () -> RegistrationEmailAddress.normalize(address));
    }
}
