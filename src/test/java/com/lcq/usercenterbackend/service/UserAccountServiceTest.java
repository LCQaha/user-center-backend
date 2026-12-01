package com.lcq.usercenterbackend.service;

import com.lcq.usercenterbackend.user.dto.UserRegisterRequestDTO;
import com.lcq.usercenterbackend.user.dto.BindEmailRequestDTO;
import com.lcq.usercenterbackend.user.dto.ResetPasswordRequestDTO;
import com.lcq.usercenterbackend.mail.MailErrorCode;
import org.springframework.boot.test.mock.mockito.MockBean;
import com.lcq.usercenterbackend.mail.RegistrationEmailVerificationService;
import com.lcq.usercenterbackend.common.PageResult;
import com.lcq.usercenterbackend.common.error.CommonErrorCodeEnum;
import com.lcq.usercenterbackend.common.error.ErrorCode;
import com.lcq.usercenterbackend.common.exception.BusinessException;
import com.lcq.usercenterbackend.user.dto.AccountProfileUpdateRequestDTO;
import com.lcq.usercenterbackend.user.dto.AdminUserQueryDTO;
import com.lcq.usercenterbackend.user.dto.ChangePasswordRequestDTO;
import com.lcq.usercenterbackend.user.dto.LoginResultDTO;
import com.lcq.usercenterbackend.user.dto.RegisterResultDTO;
import com.lcq.usercenterbackend.user.error.UserErrorCodeEnum;
import com.lcq.usercenterbackend.user.model.do_.UserAccountDO;
import com.lcq.usercenterbackend.user.model.enums.UserRoleEnum;
import com.lcq.usercenterbackend.user.service.UserAccountService;
import com.lcq.usercenterbackend.user.vo.AccountProfileVO;
import com.lcq.usercenterbackend.user.vo.AdminUserVO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.mockito.ArgumentCaptor;
import org.junit.jupiter.api.function.Executable;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.Resource;
import java.util.Arrays;
import java.util.Locale;
import java.util.UUID;

import static com.lcq.usercenterbackend.service.RegistrationRequests.registration;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.doThrow;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.anyString;

/**
 * @author lcq
 * @version 1.0
 */

@SpringBootTest
@Transactional
public class UserAccountServiceTest {

    @MockBean
    private RegistrationEmailVerificationService emailVerification;

    @Resource
    private UserAccountService userAccountService;

    @Test
    public void test1() {
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        long timestamp = System.currentTimeMillis();
        String account = "u" + timestamp;

        UserAccountDO userAccountDO = new UserAccountDO();
        userAccountDO.setId(null);
        userAccountDO.setUserAccount(account);
        userAccountDO.setPasswordHash(encoder.encode("123456"));
        userAccountDO.setNickname("lcq");
        userAccountDO.setAvatarUrl("https://api.dicebear.com/9.x/notionists/svg?seed=" + userAccountDO.getNickname());
        userAccountDO.setGender(0);
        userAccountDO.setPhone("1" + String.valueOf(timestamp).substring(3));
        userAccountDO.setEmail("aha" + timestamp + "@163.com");
        userAccountDO.setStatus(0);
        userAccountDO.setRole(0);

        boolean save = userAccountService.save(userAccountDO);

        // 1. 判断保存操作是否成功
        assertTrue(save, "保存用户应该成功");

        // 2. 自增主键是否回填
        assertNotNull(userAccountDO.getId(), "保存后用户 ID 应该被回填");

        // 3. 查询数据库，确认确实保存成功
        UserAccountDO dbUser =
                userAccountService.getById(userAccountDO.getId());

        assertNotNull(dbUser, "应该能根据 ID 查询到用户");
        assertEquals(account, dbUser.getUserAccount());
        assertEquals("lcq", dbUser.getNickname());
        assertEquals(userAccountDO.getEmail(), dbUser.getEmail());
        assertEquals(dbUser.getId(), userAccountService.login(account, "123456").getUserId());

        assertEquals(0, dbUser.getStatus());
        assertEquals(0, dbUser.getRole());

        // BCrypt 每次生成的密文可能不同，不能直接比较字符串
        assertTrue(
                encoder.matches("123456", dbUser.getPasswordHash()),
                "数据库中的密码哈希应该能匹配原密码"
        );
    }

    @Test
    public void registerShouldSaveUserAndEncryptPassword() {
        String account = newTestAccount();
        String password = "Passw0rd!";

        // 账号与昵称首尾的空格都应该在注册时被去掉。
        RegisterResultDTO registerResult = userAccountService.register(registration(
                "  " + account + "  ", "  张三  ", password, password));
        long userId = registerResult.getUserId();

        assertTrue(userId > 0, "注册成功后应该返回用户 ID");
        assertEquals(account, registerResult.getUserAccount(), "应该返回最终自定义账号");

        UserAccountDO dbUser = userAccountService.getById(userId);
        assertAll(
                () -> assertNotNull(dbUser, "注册用户应该已经写入数据库"),
                () -> assertEquals(account, dbUser.getUserAccount(), "数据库应该保存去除空格后的账号"),
                () -> assertEquals("张三", dbUser.getNickname(), "数据库应该保存去除空格后的昵称"),
                () -> assertEquals(0, dbUser.getGender(), "新用户性别默认为未知"),
                () -> assertEquals(0, dbUser.getStatus(), "新用户状态默认为正常"),
                () -> assertEquals(0, dbUser.getRole(), "新用户角色编码默认为 0"),
                () -> assertNotNull(dbUser.getCreatedAt(), "数据库应该自动填写创建时间"),
                () -> assertNotNull(dbUser.getUpdatedAt(), "数据库应该自动填写更新时间"),
                () -> assertNotEquals(password, dbUser.getPasswordHash(), "数据库不能保存明文密码")
        );

        // 头像种子取自昵称且做了 URL 编码（张三 的 UTF-8 编码）。
        assertEquals(
                "https://api.dicebear.com/9.x/notionists/svg?seed=%E5%BC%A0%E4%B8%89",
                dbUser.getAvatarUrl(),
                "默认头像应使用 URL 编码后的昵称作为种子"
        );

        assertTrue(
                new BCryptPasswordEncoder().matches(password, dbUser.getPasswordHash()),
                "注册密码应该以 BCrypt 哈希保存"
        );
    }

    @Test
    public void registerShouldGenerateDefaultAccountWhenAccountIsMissing() {
        String password = "Passw0rd!";
        String nickname = "自动账号用户";

        RegisterResultDTO registerResult =
                userAccountService.register(registration("   ", nickname, password, password));
        long userId = registerResult.getUserId();
        String expectedAccount = String.valueOf(Math.addExact(userId, 100_000L));

        UserAccountDO dbUser = userAccountService.getById(userId);
        assertAll(
                () -> assertEquals(expectedAccount, registerResult.getUserAccount()),
                () -> assertNotNull(dbUser),
                () -> assertEquals(expectedAccount, dbUser.getUserAccount()),
                // 即使登录账号是自动生成的，昵称也应保留用户提交的自定义值。
                () -> assertEquals(nickname, dbUser.getNickname())
        );

        LoginResultDTO loginResult = userAccountService.login(expectedAccount, password);
        assertEquals(userId, loginResult.getUserId(), "默认数字账号应该可以正常登录");
    }

    @Test
    public void currentlyBoundEmailShouldBlockBothRegistrationAndBindingByAnotherAccount() {
        String email = UUID.randomUUID() + "@example.test";
        UserAccountDO legacy = new UserAccountDO();
        legacy.setUserAccount(newTestAccount());
        legacy.setPasswordHash("legacy-hash");
        legacy.setEmail(email);
        assertTrue(userAccountService.save(legacy));

        UserRegisterRequestDTO request = registration(newTestAccount(), "乙", "Passw0rd!", "Passw0rd!");
        long otherId = userAccountService.register(request).getUserId();
        assertBusinessException(UserErrorCodeEnum.EMAIL_ALREADY_BOUND,
                () -> userAccountService.bindEmail(otherId, new BindEmailRequestDTO(email, request.getPassword(), "issue", "123456")));
        assertEquals(request.getEmail(), userAccountService.getById(otherId).getEmail());

        UserRegisterRequestDTO duplicate = registration(newTestAccount(), "丙", "Passw0rd!", "Passw0rd!");
        duplicate.setEmail(email.toUpperCase(Locale.ROOT));
        assertBusinessException(UserErrorCodeEnum.REGISTRATION_CONFLICT,
                () -> userAccountService.register(duplicate));
        assertEquals(0L, userAccountService.lambdaQuery()
                .eq(UserAccountDO::getUserAccount, duplicate.getUsername()).count());
        assertEquals(email, userAccountService.getById(legacy.getId()).getEmail());
    }

    @Test
    public void replacingEmailKeepsBothMailboxesReservedForTheirOwner() {
        String password = "Passw0rd!";
        String mailbox = "user" + UUID.randomUUID().toString().replace("-", "");
        String original = mailbox + "+registered@gmail.com";
        String alias = mailbox + "+new@googlemail.com";
        String replacement = UUID.randomUUID() + "@example.test";
        UserRegisterRequestDTO first = registration(newTestAccount(), "甲", password, password);
        first.setEmail(original);
        long firstId = userAccountService.register(first).getUserId();

        assertBusinessException(UserErrorCodeEnum.EMAIL_BINDING_UNCHANGED, () ->
                userAccountService.bindEmail(firstId, new BindEmailRequestDTO(alias, password, "issue", "123456")));
        assertBusinessException(UserErrorCodeEnum.CURRENT_PASSWORD_INVALID, () ->
                userAccountService.bindEmail(firstId, new BindEmailRequestDTO(replacement, "wrong", "issue", "123456")));
        assertEquals(firstId, userAccountService.login(original, password).getUserId());

        String nextTarget = UUID.randomUUID() + "@example.test";
        userAccountService.issueBindingCode(firstId, nextTarget, password, "127.0.0.1");
        ArgumentCaptor<String> originalState = ArgumentCaptor.forClass(String.class);
        verify(emailVerification).issueBinding(eq(nextTarget), anyString(), eq(firstId), originalState.capture());
        userAccountService.bindEmail(firstId, new BindEmailRequestDTO(replacement, password, "issue", "123456"));
        assertEquals(firstId, userAccountService.login(replacement, password).getUserId());
        assertBusinessException(UserErrorCodeEnum.ACCOUNT_OR_PASSWORD_INVALID, () -> userAccountService.login(original, password));
        userAccountService.issuePasswordResetCode(original, "127.0.0.1");
        verify(emailVerification).issueReset(original, "127.0.0.1", null, null);

        UserRegisterRequestDTO second = registration(newTestAccount(), "乙", password, password);
        long secondId = userAccountService.register(second).getUserId();
        assertBusinessException(UserErrorCodeEnum.EMAIL_ALREADY_BOUND, () ->
                userAccountService.bindEmail(secondId, new BindEmailRequestDTO(alias, password, "issue", "123456")));
        for (String used : Arrays.asList(original, alias, replacement)) {
            UserRegisterRequestDTO duplicate = registration(newTestAccount(), "丙", password, password);
            duplicate.setEmail(used);
            assertBusinessException(UserErrorCodeEnum.REGISTRATION_CONFLICT, () -> userAccountService.register(duplicate));
        }

        userAccountService.bindEmail(firstId, new BindEmailRequestDTO(original, password, "issue", "123456"));
        assertEquals(firstId, userAccountService.login(original, password).getUserId());
        assertEquals(2L, userAccountService.getById(firstId).getEmailBindingVersion());
        userAccountService.issueBindingCode(firstId, nextTarget, password, "127.0.0.2");
        ArgumentCaptor<String> reboundState = ArgumentCaptor.forClass(String.class);
        verify(emailVerification).issueBinding(eq(nextTarget), eq("127.0.0.2"), eq(firstId), reboundState.capture());
        assertNotEquals(originalState.getValue(), reboundState.getValue());
    }

    @ParameterizedTest
    @NullAndEmptySource
    public void accountWithoutEmailCanVerifyItsFirstMailbox(String previousEmail) {
        UserAccountDO legacy = new UserAccountDO();
        String password = "CurrentPass1!";
        legacy.setUserAccount(newTestAccount());
        legacy.setPasswordHash(new BCryptPasswordEncoder().encode(password));
        legacy.setEmail(previousEmail);
        assertTrue(userAccountService.save(legacy));

        String email = UUID.randomUUID() + "@example.test";
        userAccountService.issueBindingCode(legacy.getId(), email, password, "127.0.0.1");
        userAccountService.bindEmail(legacy.getId(), new BindEmailRequestDTO(email, password, "issue", "123456"));
        assertEquals(legacy.getId(), userAccountService.login(email, password).getUserId());
        assertEquals(1L, userAccountService.getById(legacy.getId()).getEmailBindingVersion());
    }

    @Test
    public void bindingRequiresPasswordAndCodeAndOnlyCurrentBoundEmailCanRecover() {
        String email = UUID.randomUUID() + "@example.test";
        String password = "CurrentPass1!";
        UserRegisterRequestDTO account = registration(newTestAccount(), "测试用户", password, password);
        long id = userAccountService.register(account).getUserId();

        userAccountService.issuePasswordResetCode(email, "127.0.0.1");
        verify(emailVerification).issueReset(email, "127.0.0.1", null, null);
        ResetPasswordRequestDTO reset = new ResetPasswordRequestDTO(email, "reset", "654321", "NewPass123", "NewPass123");
        assertBusinessException(MailErrorCode.INVALID_CODE, () -> userAccountService.resetPassword(reset));
        assertBusinessException(UserErrorCodeEnum.CURRENT_PASSWORD_INVALID,
                () -> userAccountService.issueBindingCode(id, email, "wrong", "127.0.0.1"));

        userAccountService.issueBindingCode(id, email, password, "127.0.0.1");
        verify(emailVerification).issueBinding(eq(email), eq("127.0.0.1"), eq(id), anyString());
        BindEmailRequestDTO invalid = new BindEmailRequestDTO(email, password, "bind", "000000");
        doThrow(new BusinessException(MailErrorCode.INVALID_CODE)).when(emailVerification)
                .consumeBinding(eq(email), eq("bind"), eq("000000"), eq(id), anyString());
        assertBusinessException(MailErrorCode.INVALID_CODE, () -> userAccountService.bindEmail(id, invalid));
        assertEquals(id, userAccountService.login(account.getEmail(), password).getUserId());

        userAccountService.bindEmail(id, new BindEmailRequestDTO(email, password, "bind", "123456"));
        assertBusinessException(UserErrorCodeEnum.EMAIL_BINDING_UNCHANGED,
                () -> userAccountService.issueBindingCode(id, email, password, "127.0.0.1"));
        userAccountService.issuePasswordResetCode(email, "127.0.0.1");
        verify(emailVerification).issueReset(eq(email), eq("127.0.0.1"), eq(id), anyString());
        userAccountService.resetPassword(reset);
        verify(emailVerification).consumeReset(eq(email), eq("reset"), eq("654321"), eq(id), anyString());
        assertEquals(id, userAccountService.login(email, reset.newPassword()).getUserId());
        assertBusinessException(UserErrorCodeEnum.ACCOUNT_OR_PASSWORD_INVALID, () -> userAccountService.login(email, password));
    }

    @Test
    public void resetMustNotDeliverForAConfusableAddressOrAnUnavailableAccount() {
        String suffix = UUID.randomUUID() + "@example.test";
        String email = "café" + suffix;
        String lookalike = "cafe" + suffix;
        String ip = "192.0.2.10";
        UserRegisterRequestDTO account = registration(newTestAccount(), "测试用户", "CurrentPass1!", "CurrentPass1!");
        account.setEmail(email);
        long id = userAccountService.register(account).getUserId();

        userAccountService.issuePasswordResetCode(lookalike, ip);
        verify(emailVerification).issueReset(lookalike, ip, null, null);
        assertBusinessException(MailErrorCode.INVALID_CODE, () -> userAccountService.resetPassword(
                new ResetPasswordRequestDTO(lookalike, "reset", "654321", "NewPass123", "NewPass123")));

        assertTrue(userAccountService.lambdaUpdate().eq(UserAccountDO::getId, id)
                .set(UserAccountDO::getStatus, 1).update());
        userAccountService.issuePasswordResetCode(email, ip);
        assertTrue(userAccountService.lambdaUpdate().eq(UserAccountDO::getId, id)
                .set(UserAccountDO::getStatus, 0).update());
        assertTrue(userAccountService.removeById(id));
        userAccountService.issuePasswordResetCode(email, ip);
        verify(emailVerification, org.mockito.Mockito.times(2)).issueReset(email, ip, null, null);
    }

    @Test
    public void registerShouldRejectDuplicateAccount() {
        String account = newTestAccount();
        String password = "Passw0rd!";

        RegisterResultDTO firstRegistration =
                userAccountService.register(registration(account, "测试昵称", password, password));
        BusinessException duplicateException = assertThrows(
                BusinessException.class,
                () -> userAccountService.register(registration(account, "测试昵称", password, password))
        );

        assertTrue(firstRegistration.getUserId() > 0, "第一次注册应该成功");
        assertSame(
                UserErrorCodeEnum.ACCOUNT_ALREADY_EXISTS,
                duplicateException.getErrorCode(),
                "重复账号应该抛出账号已存在业务异常"
        );
        assertEquals(
                1L,
                userAccountService.lambdaQuery()
                        .eq(UserAccountDO::getUserAccount, account)
                        .count(),
                "数据库中只能存在一个相同账号"
        );
    }

    @Test
    public void registerShouldRejectInvalidInput() {
        String tooLongPassword = repeat('a', 73);
        String tooLongNickname = repeat('a', 31);

        assertAll(
                () -> assertBusinessException(
                        CommonErrorCodeEnum.PARAM_ERROR,
                        () -> userAccountService.register(registration(null, "测试昵称", null, "Passw0rd!"))
                ),
                () -> assertBusinessException(
                        UserErrorCodeEnum.NICKNAME_EMPTY,
                        () -> userAccountService.register(registration(null, "   ", "Passw0rd!", "Passw0rd!"))
                ),
                () -> assertBusinessException(
                        UserErrorCodeEnum.NICKNAME_TOO_LONG,
                        () -> userAccountService.register(registration(null, tooLongNickname, "Passw0rd!", "Passw0rd!"))
                ),
                () -> assertBusinessException(
                        UserErrorCodeEnum.ACCOUNT_FORMAT_INVALID,
                        () -> userAccountService.register(registration("001", "测试昵称", "Passw0rd!", "Passw0rd!"))
                ),
                () -> assertBusinessException(
                        UserErrorCodeEnum.PASSWORD_TOO_SHORT,
                        () -> userAccountService.register(registration(newTestAccount(), "测试昵称", "1234567", "1234567"))
                ),
                () -> assertBusinessException(
                        UserErrorCodeEnum.PASSWORD_TOO_LONG,
                        () -> userAccountService.register(registration(newTestAccount(), "测试昵称", tooLongPassword, tooLongPassword))
                ),
                () -> assertBusinessException(
                        UserErrorCodeEnum.PASSWORD_MISMATCH,
                        () -> userAccountService.register(registration(newTestAccount(), "测试昵称", "Passw0rd!", "different"))
                )
        );
    }

    @Test
    public void deleteUserShouldRequirePasswordAndConfirmationWord() {
        String account = newTestAccount();
        String password = "Passw0rd!";
        long userId = userAccountService.register(registration(account, "待注销用户", password, password)).getUserId();

        // 确认词必须精确等于 DELETE
        BusinessException badConfirmation = assertThrows(
                BusinessException.class,
                () -> userAccountService.deleteUser(userId, password, "delete")
        );
        assertSame(
                UserErrorCodeEnum.DELETE_CONFIRMATION_INVALID,
                badConfirmation.getErrorCode()
        );

        // 当前密码不能为空
        BusinessException blankPassword = assertThrows(
                BusinessException.class,
                () -> userAccountService.deleteUser(userId, "", "DELETE")
        );
        assertSame(
                UserErrorCodeEnum.DELETE_CONFIRMATION_INVALID,
                blankPassword.getErrorCode()
        );

        // 当前密码不匹配
        BusinessException wrongPassword = assertThrows(
                BusinessException.class,
                () -> userAccountService.deleteUser(userId, "WrongPass1!", "DELETE")
        );
        assertSame(
                UserErrorCodeEnum.DELETE_PASSWORD_INVALID,
                wrongPassword.getErrorCode()
        );

        // 以上校验失败都不应删除账号
        assertEquals(
                1L,
                userAccountService.lambdaQuery()
                        .eq(UserAccountDO::getUserAccount, account)
                        .count(),
                "双重确认失败不应删除账号"
        );
    }

    @Test
    public void deleteUserShouldSoftDeleteAfterDoubleConfirmationPasses() {
        String account = newTestAccount();
        String password = "Passw0rd!";
        UserRegisterRequestDTO request = registration(account, "待注销用户", password, password);
        long userId = userAccountService.register(request).getUserId();

        assertTrue(userAccountService.deleteUser(userId, password, "DELETE"));

        // 逻辑删除生效：按账号查询与登录都找不到该用户
        assertEquals(
                0L,
                userAccountService.lambdaQuery()
                        .eq(UserAccountDO::getUserAccount, account)
                        .count(),
                "注销后账号应被逻辑删除"
        );
        BusinessException loginAfterDelete = assertThrows(
                BusinessException.class,
                () -> userAccountService.login(account, password)
        );
        assertSame(
                UserErrorCodeEnum.ACCOUNT_OR_PASSWORD_INVALID,
                loginAfterDelete.getErrorCode()
        );
        assertBusinessException(UserErrorCodeEnum.ACCOUNT_OR_PASSWORD_INVALID,
                () -> userAccountService.login(request.getEmail(), password));
    }

    @Test
    public void accountManagementFlowShouldPersistAndReturnFrontendContract() {
        String originalPassword = "Passw0rd!";
        String newPassword = "NewPassw0rd!";
        String operatorAccount = newTestAccount();
        String targetAccount = newTestAccount();
        long operatorId = userAccountService.register(registration(
                operatorAccount, "超级管理员", originalPassword, originalPassword)).getUserId();
        long targetId = userAccountService.register(registration(
                targetAccount, "待管理用户", originalPassword, originalPassword)).getUserId();

        UserAccountDO operatorRole = new UserAccountDO();
        operatorRole.setId(operatorId);
        operatorRole.setRole(UserRoleEnum.SUPER_ADMIN.getCode());
        assertTrue(userAccountService.updateById(operatorRole));

        AccountProfileUpdateRequestDTO profileUpdate = new AccountProfileUpdateRequestDTO();
        String updatedTargetAccount = newTestAccount();
        profileUpdate.setUserAccount(updatedTargetAccount);
        profileUpdate.setNickname("  新昵称  ");
        profileUpdate.setGender(2);
        profileUpdate.setAvatarUrl("https://example.com/avatar.png");
        assertTrue(userAccountService.updateProfile(targetId, profileUpdate));

        long phoneSuffix = Math.floorMod(System.nanoTime(), 10_000_000_000L);
        String phone = "1" + String.format("%010d", phoneSuffix);
        String email = "Managed." + UUID.randomUUID().toString().substring(0, 8)
                + "@Example.test";
        assertTrue(userAccountService.bindPhone(targetId, phone));
        userAccountService.bindEmail(targetId, new BindEmailRequestDTO(email, originalPassword, "issue", "123456"));

        AccountProfileVO profile = userAccountService.getAccountProfile(targetId);
        assertAll(
                () -> assertEquals(updatedTargetAccount, profile.getUserAccount()),
                () -> assertEquals("新昵称", profile.getName()),
                () -> assertEquals("https://example.com/avatar.png", profile.getAvatar()),
                () -> assertEquals("user", profile.getAccess()),
                () -> assertEquals(2, profile.getGender()),
                () -> assertEquals(phone, profile.getPhone()),
                () -> assertEquals(email.toLowerCase(), profile.getEmail()),
                () -> assertNotNull(profile.getCreatedAt())
        );

        ChangePasswordRequestDTO passwordRequest = new ChangePasswordRequestDTO();
        passwordRequest.setOldPassword(originalPassword);
        passwordRequest.setNewPassword(newPassword);
        passwordRequest.setConfirm(newPassword);
        assertTrue(userAccountService.changePassword(targetId, passwordRequest));
        assertEquals(targetId,
                userAccountService.login(updatedTargetAccount, newPassword).getUserId());

        assertTrue(userAccountService.unbindPhone(targetId));
        AccountProfileVO unboundProfile = userAccountService.getAccountProfile(targetId);
        assertNull(unboundProfile.getPhone());
        assertEquals(email.toLowerCase(Locale.ROOT), unboundProfile.getEmail());

        AdminUserQueryDTO adminQuery = new AdminUserQueryDTO();
        adminQuery.setUserid(updatedTargetAccount);
        PageResult<AdminUserVO> adminPage =
                userAccountService.listAdminUsers(operatorId, adminQuery);
        assertAll(
                () -> assertEquals(1L, adminPage.getTotal()),
                () -> assertEquals(1, adminPage.getList().size()),
                () -> assertEquals(updatedTargetAccount,
                        adminPage.getList().get(0).getUserAccount()),
                () -> assertEquals("user", adminPage.getList().get(0).getRole())
        );

        assertTrue(userAccountService.changeUserRole(
                operatorId, updatedTargetAccount, "admin"));
        assertEquals(
                UserRoleEnum.ADMIN.getCode(),
                userAccountService.getById(targetId).getRole()
        );
    }

    private void assertBusinessException(ErrorCode expectedErrorCode, Executable executable) {
        BusinessException exception = assertThrows(BusinessException.class, executable);
        assertSame(expectedErrorCode, exception.getErrorCode());
        assertEquals(expectedErrorCode.getCode(), exception.getCode());
    }

    /**
     * 生成满足注册规则且几乎不会重复的测试账号。
     */
    private String newTestAccount() {
        return "u" + UUID.randomUUID()
                .toString()
                .replace("-", "")
                .substring(0, 12);
    }

    /**
     * Java 8 没有 String.repeat，测试中用该方法生成指定长度的字符串。
     */
    private String repeat(char value, int length) {
        char[] chars = new char[length];
        Arrays.fill(chars, value);
        return new String(chars);
    }
}
