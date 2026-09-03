package com.lcq.usercenterbackend.service;

import com.lcq.usercenterbackend.user.dto.RegisterResultDTO;
import com.lcq.usercenterbackend.user.mapper.UserAccountMapper;
import com.lcq.usercenterbackend.user.model.do_.UserAccountDO;
import com.lcq.usercenterbackend.user.service.impl.UserAccountServiceImpl;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
        UserAccountServiceImpl service = new UserAccountServiceImpl(passwordEncoder);
        ReflectionTestUtils.setField(service, "baseMapper", userAccountMapper);

        when(passwordEncoder.encode("Passw0rd!")).thenReturn("password-hash");
        when(userAccountMapper.insert(any(UserAccountDO.class))).thenAnswer(invocation -> {
            UserAccountDO insertedUser = invocation.getArgument(0);
            insertedUser.setId(42L);
            return 1;
        });
        when(userAccountMapper.updateById(any(UserAccountDO.class))).thenReturn(1);

        RegisterResultDTO result = service.register(null, "Passw0rd!", "Passw0rd!");

        assertEquals(42L, result.getUserId());
        assertEquals("100042", result.getUserAccount());

        ArgumentCaptor<UserAccountDO> insertedCaptor =
                ArgumentCaptor.forClass(UserAccountDO.class);
        verify(userAccountMapper).insert(insertedCaptor.capture());
        assertTrue(insertedCaptor.getValue().getUserAccount().startsWith("tmp_"));

        ArgumentCaptor<UserAccountDO> updatedCaptor =
                ArgumentCaptor.forClass(UserAccountDO.class);
        verify(userAccountMapper).updateById(updatedCaptor.capture());
        UserAccountDO accountUpdate = updatedCaptor.getValue();
        assertEquals(42L, accountUpdate.getId());
        assertEquals("100042", accountUpdate.getUserAccount());
        assertEquals("100042", accountUpdate.getNickname());
    }

    @Test
    void registerShouldKeepProvidedCustomAccount() {
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        UserAccountServiceImpl service = new UserAccountServiceImpl(passwordEncoder);
        ReflectionTestUtils.setField(service, "baseMapper", userAccountMapper);

        when(passwordEncoder.encode("Passw0rd!")).thenReturn("password-hash");
        when(userAccountMapper.selectCount(any())).thenReturn(0L);
        when(userAccountMapper.insert(any(UserAccountDO.class))).thenAnswer(invocation -> {
            UserAccountDO insertedUser = invocation.getArgument(0);
            insertedUser.setId(42L);
            return 1;
        });

        RegisterResultDTO result =
                service.register("  customAccount  ", "Passw0rd!", "Passw0rd!");

        assertEquals(42L, result.getUserId());
        assertEquals("customAccount", result.getUserAccount());
        verify(userAccountMapper, never()).updateById(any(UserAccountDO.class));
    }
}
