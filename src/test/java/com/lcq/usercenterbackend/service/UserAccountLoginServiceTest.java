package com.lcq.usercenterbackend.service;

import org.springframework.boot.test.mock.mockito.MockBean;
import com.lcq.usercenterbackend.mail.RegistrationEmailVerificationService;
import com.lcq.usercenterbackend.common.error.CommonErrorCodeEnum;
import com.lcq.usercenterbackend.common.error.ErrorCode;
import com.lcq.usercenterbackend.common.exception.BusinessException;
import com.lcq.usercenterbackend.user.dto.CurrentUserDTO;
import com.lcq.usercenterbackend.user.dto.BindEmailRequestDTO;
import com.lcq.usercenterbackend.user.dto.LoginResultDTO;
import com.lcq.usercenterbackend.user.dto.UserRegisterRequestDTO;
import com.lcq.usercenterbackend.user.error.UserErrorCodeEnum;
import com.lcq.usercenterbackend.user.model.do_.UserAccountDO;
import com.lcq.usercenterbackend.user.service.UserAccountService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.Resource;
import java.util.Arrays;
import java.util.Locale;
import java.util.UUID;

import static com.lcq.usercenterbackend.service.RegistrationRequests.registration;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Transactional
public class UserAccountLoginServiceTest {

    @MockBean
    private RegistrationEmailVerificationService emailVerification;

    private static final String TEST_PASSWORD = "Passw0rd!";

    @Resource
    private UserAccountService userAccountService;

    @Test
    public void loginShouldReturnUserIdAndUpdateLastLoginTime() {
        String account = newTestAccount();
        long registeredUserId = registerTestUser(account);

        LoginResultDTO loginResult = userAccountService.login(
                "  " + account + "  ",
                TEST_PASSWORD
        );

        assertEquals(registeredUserId, loginResult.getUserId(), "登录成功应该返回用户 ID");
        assertEquals("user", loginResult.getAccess(), "普通用户登录后应该获得 user 权限");

        UserAccountDO dbUser = userAccountService.getById(registeredUserId);
        assertNotNull(dbUser, "登录用户应该存在");
        assertNotNull(dbUser.getLastLoginAt(), "登录成功后应该更新最后登录时间");
    }

    @Test
    public void passwordLoginShouldFollowTheCurrentlyBoundEmail() {
        String account = newTestAccount();
        String suffix = UUID.randomUUID() + "@example.test";
        String email = "cafe" + suffix;
        UserRegisterRequestDTO request = registration(account, account, TEST_PASSWORD, TEST_PASSWORD);
        request.setEmail(email);
        long id = userAccountService.register(request).getUserId();

        LoginResultDTO result = userAccountService.login("  " + email.toUpperCase(Locale.ROOT) + "  ", TEST_PASSWORD);
        assertEquals(id, result.getUserId());
        assertEquals("user", result.getAccess());
        assertNotNull(userAccountService.getById(id).getLastLoginAt());

        // MySQL 的 ai_ci 排序规则将这两个地址视作相等；登录只接受实际绑定的那个。
        String replacement = "café" + suffix;
        assertBusinessException(UserErrorCodeEnum.ACCOUNT_OR_PASSWORD_INVALID,
                () -> userAccountService.login(replacement, TEST_PASSWORD));
        userAccountService.bindEmail(id, new BindEmailRequestDTO(replacement, TEST_PASSWORD, "issue", "123456"));
        assertBusinessException(UserErrorCodeEnum.ACCOUNT_OR_PASSWORD_INVALID,
                () -> userAccountService.login(email, TEST_PASSWORD));
        assertEquals(id, userAccountService.login(replacement, TEST_PASSWORD).getUserId());

        assertEquals(id, userAccountService.login(account, TEST_PASSWORD).getUserId());
    }

    @Test
    public void loginShouldThrowCorrectErrorForInvalidCredentials() {
        String account = newTestAccount();
        long registeredUserId = registerTestUser(account);
        String tooLongPassword = repeat('a', 73);

        assertAll(
                () -> assertBusinessException(
                        CommonErrorCodeEnum.PARAM_ERROR,
                        () -> userAccountService.login(null, TEST_PASSWORD)
                ),
                () -> assertBusinessException(
                        CommonErrorCodeEnum.PARAM_ERROR,
                        () -> userAccountService.login(account, " ")
                ),
                () -> assertBusinessException(
                        UserErrorCodeEnum.ACCOUNT_OR_PASSWORD_INVALID,
                        () -> userAccountService.login(newTestAccount(), TEST_PASSWORD)
                ),
                () -> assertBusinessException(
                        UserErrorCodeEnum.ACCOUNT_OR_PASSWORD_INVALID,
                        () -> userAccountService.login(account, "WrongPwd!")
                ),
                () -> assertBusinessException(
                        UserErrorCodeEnum.ACCOUNT_OR_PASSWORD_INVALID,
                        () -> userAccountService.login("001", TEST_PASSWORD)
                ),
                () -> assertBusinessException(
                        UserErrorCodeEnum.ACCOUNT_OR_PASSWORD_INVALID,
                        () -> userAccountService.login(account, tooLongPassword)
                )
        );

        UserAccountDO dbUser = userAccountService.getById(registeredUserId);
        assertNull(dbUser.getLastLoginAt(), "登录失败不能更新最后登录时间");
    }

    @Test
    public void loginShouldThrowCorrectErrorForAccountStatus() {
        String account = newTestAccount();
        long registeredUserId = registerTestUser(account);
        String email = userAccountService.getById(registeredUserId).getEmail();

        updateUserStatus(registeredUserId, 1);
        assertAll(
                () -> assertBusinessException(
                        UserErrorCodeEnum.ACCOUNT_OR_PASSWORD_INVALID,
                        () -> userAccountService.login(account, "WrongPwd!")
                ),
                () -> assertBusinessException(
                        UserErrorCodeEnum.ACCOUNT_DISABLED,
                        () -> userAccountService.login(account, TEST_PASSWORD)
                ),
                () -> assertBusinessException(
                        UserErrorCodeEnum.ACCOUNT_OR_PASSWORD_INVALID,
                        () -> userAccountService.login(email, "WrongPwd!")
                ),
                () -> assertBusinessException(
                        UserErrorCodeEnum.ACCOUNT_DISABLED,
                        () -> userAccountService.login(email, TEST_PASSWORD)
                )
        );

        updateUserStatus(registeredUserId, 2);
        assertBusinessException(
                UserErrorCodeEnum.ACCOUNT_CANCELLED,
                () -> userAccountService.login(account, TEST_PASSWORD)
        );

        updateUserStatus(registeredUserId, 99);
        assertBusinessException(
                UserErrorCodeEnum.ACCOUNT_UNAVAILABLE,
                () -> userAccountService.login(account, TEST_PASSWORD)
        );
    }

    @Test
    public void currentUserShouldReturnFreshProfileAndValidateSessionUser() {
        String account = newTestAccount();
        long registeredUserId = registerTestUser(account);
        UserAccountDO updatedUser = new UserAccountDO();
        updatedUser.setId(registeredUserId);
        updatedUser.setNickname("新的昵称");
        updatedUser.setAvatarUrl("/new-avatar.png");
        assertTrue(userAccountService.updateById(updatedUser), "用户资料应该更新成功");

        CurrentUserDTO currentUser = userAccountService.getCurrentUser(registeredUserId);

        assertAll(
                () -> assertEquals(registeredUserId, currentUser.getUserId()),
                () -> assertEquals(account, currentUser.getUserAccount()),
                () -> assertEquals("新的昵称", currentUser.getNickname()),
                () -> assertEquals("/new-avatar.png", currentUser.getAvatarUrl()),
                () -> assertEquals("user", currentUser.getAccess())
        );

        updateUserStatus(registeredUserId, 1);
        assertBusinessException(
                UserErrorCodeEnum.ACCOUNT_DISABLED,
                () -> userAccountService.getCurrentUser(registeredUserId)
        );
        assertBusinessException(
                UserErrorCodeEnum.NOT_LOGGED_IN,
                () -> userAccountService.getCurrentUser(Long.MAX_VALUE)
        );
    }

    private void assertBusinessException(ErrorCode expectedErrorCode, Executable executable) {
        BusinessException exception = assertThrows(BusinessException.class, executable);
        assertSame(expectedErrorCode, exception.getErrorCode());
        assertEquals(expectedErrorCode.getCode(), exception.getCode());
    }

    private long registerTestUser(String account) {
        long userId = userAccountService.register(registration(account, account, TEST_PASSWORD, TEST_PASSWORD))
                .getUserId();
        assertTrue(userId > 0, "登录测试的前置注册应该成功");
        return userId;
    }

    private void updateUserStatus(long userId, int status) {
        UserAccountDO user = new UserAccountDO();
        user.setId(userId);
        user.setStatus(status);
        assertTrue(userAccountService.updateById(user), "测试账号状态应该更新成功");
    }

    private String newTestAccount() {
        return "u" + UUID.randomUUID()
                .toString()
                .replace("-", "")
                .substring(0, 12);
    }

    private String repeat(char value, int length) {
        char[] chars = new char[length];
        Arrays.fill(chars, value);
        return new String(chars);
    }
}
