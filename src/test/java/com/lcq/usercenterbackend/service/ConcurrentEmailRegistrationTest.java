package com.lcq.usercenterbackend.service;

import com.lcq.usercenterbackend.common.exception.BusinessException;
import com.lcq.usercenterbackend.mail.RegistrationEmailVerificationService;
import com.lcq.usercenterbackend.user.dto.UserRegisterRequestDTO;
import com.lcq.usercenterbackend.user.error.UserErrorCodeEnum;
import com.lcq.usercenterbackend.user.service.UserAccountService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static com.lcq.usercenterbackend.service.RegistrationRequests.registration;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class ConcurrentEmailRegistrationTest {
    @Autowired UserAccountService accounts;
    @Autowired JdbcTemplate jdbc;
    @MockBean RegistrationEmailVerificationService verification;

    @Test
    void simultaneousRegistrationsOfTheSameAddressCreateOneAccount() throws Exception {
        String address = UUID.randomUUID() + "@example.test";
        var ready = new CountDownLatch(2);
        Callable<Boolean> register = () -> {
            UserRegisterRequestDTO request = registration(null, "并发注册", "Passw0rd!", "Passw0rd!");
            request.setEmail(address);
            ready.countDown();
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            try {
                accounts.register(request);
                return true;
            } catch (BusinessException e) {
                assertEquals(UserErrorCodeEnum.REGISTRATION_CONFLICT, e.getErrorCode());
                return false;
            }
        };
        var pool = Executors.newFixedThreadPool(2);
        try {
            var first = pool.submit(register);
            var second = pool.submit(register);
            assertNotEquals(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM user_account WHERE email = ?", Integer.class, address));
        } finally {
            pool.shutdownNow();
            jdbc.update("DELETE FROM user_account WHERE email = ?", address);
        }
    }
}
