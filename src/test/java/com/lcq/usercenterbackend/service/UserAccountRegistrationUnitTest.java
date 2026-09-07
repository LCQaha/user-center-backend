package com.lcq.usercenterbackend.service;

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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserAccountRegistrationUnitTest {

    @Test
    void registerShouldReplaceTemporaryAccountWithIdBasedDefault() {
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        UserAccountServiceImpl service = new UserAccountServiceImpl(
                passwordEncoder, mock(UserBanService.class));
        ReflectionTestUtils.setField(service, "baseMapper", userAccountMapper);

        when(passwordEncoder.encode("Passw0rd!")).thenReturn("password-hash");
        when(userAccountMapper.insert(any(UserAccountDO.class))).thenAnswer(invocation -> {
            UserAccountDO insertedUser = invocation.getArgument(0);
            insertedUser.setId(42L);
            return 1;
        });
        when(userAccountMapper.updateById(any(UserAccountDO.class))).thenReturn(1);

        RegisterResultDTO result =
                service.register(null, "测试昵称", "Passw0rd!", "Passw0rd!");

        assertEquals(42L, result.getUserId());
        assertEquals("100042", result.getUserAccount());

        ArgumentCaptor<UserAccountDO> insertedCaptor =
                ArgumentCaptor.forClass(UserAccountDO.class);
        verify(userAccountMapper).insert(insertedCaptor.capture());
        UserAccountDO insertedUser = insertedCaptor.getValue();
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
                passwordEncoder, mock(UserBanService.class));
        ReflectionTestUtils.setField(service, "baseMapper", userAccountMapper);

        when(passwordEncoder.encode("Passw0rd!")).thenReturn("password-hash");
        when(userAccountMapper.selectCount(any())).thenReturn(0L);
        when(userAccountMapper.insert(any(UserAccountDO.class))).thenAnswer(invocation -> {
            UserAccountDO insertedUser = invocation.getArgument(0);
            insertedUser.setId(42L);
            return 1;
        });

        RegisterResultDTO result =
                service.register("  customAccount  ", "  新昵称  ", "Passw0rd!", "Passw0rd!");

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
    void registerShouldRejectBlankNickname() {
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        UserAccountServiceImpl service = new UserAccountServiceImpl(
                passwordEncoder, mock(UserBanService.class));
        ReflectionTestUtils.setField(service, "baseMapper", userAccountMapper);

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> service.register(null, "   ", "Passw0rd!", "Passw0rd!")
        );

        assertSame(UserErrorCodeEnum.NICKNAME_EMPTY, exception.getErrorCode());
        verify(userAccountMapper, never()).insert(any(UserAccountDO.class));
    }

    @Test
    void registerShouldRejectNicknameLongerThanThirtyChars() {
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        UserAccountServiceImpl service = new UserAccountServiceImpl(
                passwordEncoder, mock(UserBanService.class));
        ReflectionTestUtils.setField(service, "baseMapper", userAccountMapper);

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> service.register(null, "超长".repeat(16), "Passw0rd!", "Passw0rd!")
        );

        assertSame(UserErrorCodeEnum.NICKNAME_TOO_LONG, exception.getErrorCode());
        verify(userAccountMapper, never()).insert(any(UserAccountDO.class));
    }
}
