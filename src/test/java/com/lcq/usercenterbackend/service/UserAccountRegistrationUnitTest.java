package com.lcq.usercenterbackend.service;

import org.springframework.context.ApplicationEventPublisher;
import com.lcq.usercenterbackend.user.dto.UserRegisterRequestDTO;
import com.lcq.usercenterbackend.common.error.CommonErrorCodeEnum;
import org.mockito.InOrder;
import com.lcq.usercenterbackend.mail.RegistrationEmailVerificationService;
import com.lcq.usercenterbackend.common.exception.BusinessException;
import com.lcq.usercenterbackend.user.dto.RegisterResultDTO;
import com.lcq.usercenterbackend.user.error.UserErrorCodeEnum;
import com.lcq.usercenterbackend.user.mapper.UserAccountMapper;
import com.lcq.usercenterbackend.user.model.do_.UserAccountDO;
import com.lcq.usercenterbackend.user.service.UserBanService;
import com.lcq.usercenterbackend.user.service.impl.UserAccountServiceImpl;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import static com.lcq.usercenterbackend.service.RegistrationRequests.registration;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserAccountRegistrationUnitTest {

    private final RegistrationEmailVerificationService verification = mock(RegistrationEmailVerificationService.class);

    @Test
    void registerShouldReplaceTemporaryAccountWithIdBasedDefault() {
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        UserAccountServiceImpl service = new UserAccountServiceImpl(
                passwordEncoder, mock(UserBanService.class), verification, mock(ApplicationEventPublisher.class));
        ReflectionTestUtils.setField(service, "baseMapper", userAccountMapper);

        when(userAccountMapper.claimEmail(eq(42L), anyString())).thenReturn(true);
        when(passwordEncoder.encode("Passw0rd!")).thenReturn("password-hash");
        when(userAccountMapper.insert(any(UserAccountDO.class))).thenAnswer(invocation -> {
            UserAccountDO insertedUser = invocation.getArgument(0);
            insertedUser.setId(42L);
            return 1;
        });
        when(userAccountMapper.updateById(any(UserAccountDO.class))).thenReturn(1);

        UserRegisterRequestDTO request = registration(null, "测试昵称", "Passw0rd!", "Passw0rd!");
        request.setEmail("  Tester@Example.TEST  ");
        RegisterResultDTO result = service.register(request);

        assertEquals(42L, result.getUserId());
        assertEquals("100042", result.getUserAccount());

        ArgumentCaptor<UserAccountDO> insertedCaptor =
                ArgumentCaptor.forClass(UserAccountDO.class);
        InOrder calls = inOrder(verification, userAccountMapper);
        calls.verify(verification).consume("tester@example.test", request.getIssueId(), request.getCode());
        calls.verify(userAccountMapper).insert(insertedCaptor.capture());
        calls.verify(userAccountMapper).claimEmail(42L, "tester@example.test");
        UserAccountDO insertedUser = insertedCaptor.getValue();
        assertEquals("tester@example.test", insertedUser.getEmail());
        assertTrue(insertedUser.getUserAccount().startsWith("tmp_"));
        assertEquals("测试昵称", insertedUser.getNickname());

        ArgumentCaptor<UserAccountDO> updatedCaptor =
                ArgumentCaptor.forClass(UserAccountDO.class);
        verify(userAccountMapper).updateById(updatedCaptor.capture());
        UserAccountDO accountUpdate = updatedCaptor.getValue();
        assertEquals(42L, accountUpdate.getId());
        assertEquals("100042", accountUpdate.getUserAccount());
        // 默认账号回填只更新登录账号，不应覆盖用户自定义的昵称。
        assertNull(accountUpdate.getNickname());
    }

    @Test
    void registerShouldKeepProvidedCustomAccount() {
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        UserAccountServiceImpl service = new UserAccountServiceImpl(
                passwordEncoder, mock(UserBanService.class), verification, mock(ApplicationEventPublisher.class));
        ReflectionTestUtils.setField(service, "baseMapper", userAccountMapper);

        when(userAccountMapper.claimEmail(eq(42L), anyString())).thenReturn(true);
        when(passwordEncoder.encode("Passw0rd!")).thenReturn("password-hash");
        when(userAccountMapper.selectCount(any())).thenReturn(0L);
        when(userAccountMapper.insert(any(UserAccountDO.class))).thenAnswer(invocation -> {
            UserAccountDO insertedUser = invocation.getArgument(0);
            insertedUser.setId(42L);
            return 1;
        });

        UserRegisterRequestDTO request = registration("  customAccount  ", "  新昵称  ", "Passw0rd!", "Passw0rd!");
        RegisterResultDTO result = service.register(request);

        assertEquals(42L, result.getUserId());
        assertEquals("customAccount", result.getUserAccount());
        ArgumentCaptor<UserAccountDO> insertedCaptor =
                ArgumentCaptor.forClass(UserAccountDO.class);
        verify(userAccountMapper).insert(insertedCaptor.capture());
        // 昵称与账号一样会去除首尾空白后保存。
        assertEquals("新昵称", insertedCaptor.getValue().getNickname());
        verify(userAccountMapper, never()).updateById(any(UserAccountDO.class));
    }

    @Test
    void registerShouldNotInsertWhenProofIsRejected() {
        UserAccountMapper mapper = mock(UserAccountMapper.class);
        UserAccountServiceImpl service = new UserAccountServiceImpl(
                mock(PasswordEncoder.class), mock(UserBanService.class), verification, mock(ApplicationEventPublisher.class));
        ReflectionTestUtils.setField(service, "baseMapper", mapper);
        UserRegisterRequestDTO request = registration(null, "测试昵称", "Passw0rd!", "Passw0rd!");
        BusinessException rejection = new BusinessException(CommonErrorCodeEnum.PARAM_ERROR);
        doThrow(rejection).when(verification).consume(request.getEmail(), request.getIssueId(), request.getCode());

        assertSame(rejection, assertThrows(BusinessException.class, () -> service.register(request)));
        verify(mapper, never()).insert(any(UserAccountDO.class));
    }

    @Test
    void registerShouldRejectBlankNickname() {
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        UserAccountServiceImpl service = new UserAccountServiceImpl(
                passwordEncoder, mock(UserBanService.class), verification, mock(ApplicationEventPublisher.class));
        ReflectionTestUtils.setField(service, "baseMapper", userAccountMapper);

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> service.register(registration(null, "   ", "Passw0rd!", "Passw0rd!"))
        );

        assertSame(UserErrorCodeEnum.NICKNAME_EMPTY, exception.getErrorCode());
        verify(userAccountMapper, never()).insert(any(UserAccountDO.class));
    }

    @Test
    void registerShouldRejectNicknameLongerThanThirtyChars() {
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        UserAccountServiceImpl service = new UserAccountServiceImpl(
                passwordEncoder, mock(UserBanService.class), verification, mock(ApplicationEventPublisher.class));
        ReflectionTestUtils.setField(service, "baseMapper", userAccountMapper);

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> service.register(registration(null, "超长".repeat(16), "Passw0rd!", "Passw0rd!"))
        );

        assertSame(UserErrorCodeEnum.NICKNAME_TOO_LONG, exception.getErrorCode());
        verify(userAccountMapper, never()).insert(any(UserAccountDO.class));
    }
}
