package com.lcq.usercenterbackend.service;

import org.springframework.context.ApplicationEventPublisher;
import com.lcq.usercenterbackend.mail.RegistrationEmailVerificationService;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lcq.usercenterbackend.common.PageResult;
import com.lcq.usercenterbackend.common.exception.BusinessException;
import com.lcq.usercenterbackend.user.dto.AccountProfileUpdateRequestDTO;
import com.lcq.usercenterbackend.user.dto.AdminUserQueryDTO;
import com.lcq.usercenterbackend.user.dto.ChangePasswordRequestDTO;
import com.lcq.usercenterbackend.user.error.UserErrorCodeEnum;
import com.lcq.usercenterbackend.user.exception.AccountBannedException;
import com.lcq.usercenterbackend.user.mapper.UserAccountMapper;
import com.lcq.usercenterbackend.user.model.do_.UserAccountDO;
import com.lcq.usercenterbackend.user.model.enums.UserRoleEnum;
import com.lcq.usercenterbackend.user.service.impl.UserAccountServiceImpl;
import com.lcq.usercenterbackend.user.service.UserBanService;
import com.lcq.usercenterbackend.user.vo.AccountProfileVO;
import com.lcq.usercenterbackend.user.vo.AdminUserVO;
import com.lcq.usercenterbackend.user.vo.BanNoticeVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserAccountManagementUnitTest {

    private UserAccountMapper mapper;
    private PasswordEncoder passwordEncoder;
    private UserBanService userBanService;
    private UserAccountServiceImpl service;

    @BeforeEach
    void setUp() {
        if (TableInfoHelper.getTableInfo(UserAccountDO.class) == null) {
            TableInfoHelper.initTableInfo(
                    new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                    UserAccountDO.class
            );
        }
        mapper = mock(UserAccountMapper.class);
        passwordEncoder = mock(PasswordEncoder.class);
        userBanService = mock(UserBanService.class);
        service = new UserAccountServiceImpl(
                passwordEncoder, userBanService, mock(RegistrationEmailVerificationService.class), mock(ApplicationEventPublisher.class));
        ReflectionTestUtils.setField(service, "baseMapper", mapper);
    }

    @Test
    void profileShouldMapAllFieldsWithoutExposingPasswordHash() {
        UserAccountDO user = normalUser(42L, "zhangsan", UserRoleEnum.USER);
        user.setPhone("13812345678");
        user.setEmail("user@example.com");
        user.setCreatedAt(LocalDateTime.of(2026, 9, 4, 10, 20, 30));
        when(mapper.selectById(42L)).thenReturn(user);

        AccountProfileVO profile = service.getAccountProfile(42L);

        assertEquals("zhangsan", profile.getUserAccount());
        assertEquals("测试用户", profile.getName());
        assertEquals("user", profile.getAccess());
        assertEquals("13812345678", profile.getPhone());
        assertEquals("2026-09-04 10:20:30", profile.getCreatedAt());
    }

    @Test
    void disabledAccountShouldExposePublicBanNotice() {
        UserAccountDO disabled = normalUser(42L, "zhangsan", UserRoleEnum.USER);
        disabled.setStatus(1);
        BanNoticeVO notice = new BanNoticeVO(
                "发布违规内容",
                LocalDateTime.now().minusDays(1),
                LocalDateTime.now().plusDays(6),
                false
        );
        when(mapper.selectById(42L)).thenReturn(disabled);
        when(userBanService.resolveActiveBan(42L)).thenReturn(notice);

        AccountBannedException exception = assertThrows(
                AccountBannedException.class,
                () -> service.getCurrentUser(42L)
        );

        assertSame(notice, exception.getBanNotice());
    }

    @Test
    void expiredBanShouldAllowUserAfterServiceRestoresStatus() {
        UserAccountDO disabled = normalUser(42L, "zhangsan", UserRoleEnum.USER);
        disabled.setStatus(1);
        UserAccountDO restored = normalUser(42L, "zhangsan", UserRoleEnum.USER);
        when(mapper.selectById(42L)).thenReturn(disabled, restored);
        when(userBanService.resolveActiveBan(42L)).thenReturn(null);

        assertEquals("zhangsan", service.getCurrentUser(42L).getUserAccount());
    }

    @Test
    void updateProfileShouldTrimAndPersistAllowedFields() {
        when(mapper.selectById(42L))
                .thenReturn(normalUser(42L, "zhangsan", UserRoleEnum.USER));
        when(mapper.updateById(any(UserAccountDO.class))).thenReturn(1);
        AccountProfileUpdateRequestDTO request = new AccountProfileUpdateRequestDTO();
        request.setUserAccount("lisi");
        request.setNickname("  新昵称  ");
        request.setGender(2);
        request.setAvatarUrl("https://example.com/new-avatar.png");

        assertTrue(service.updateProfile(42L, request));

        ArgumentCaptor<UserAccountDO> captor = ArgumentCaptor.forClass(UserAccountDO.class);
        verify(mapper).updateById(captor.capture());
        assertEquals("lisi", captor.getValue().getUserAccount());
        assertEquals("新昵称", captor.getValue().getNickname());
        assertEquals(2, captor.getValue().getGender());
        assertEquals(
                "https://example.com/new-avatar.png",
                captor.getValue().getAvatarUrl()
        );
    }

    @Test
    void updateProfileShouldRejectAccountAlreadyUsedByAnotherUser() {
        when(mapper.selectById(42L))
                .thenReturn(normalUser(42L, "zhangsan", UserRoleEnum.USER));
        when(mapper.selectCount(any(Wrapper.class))).thenReturn(1L);
        AccountProfileUpdateRequestDTO request = new AccountProfileUpdateRequestDTO();
        request.setUserAccount("lisi");

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> service.updateProfile(42L, request)
        );

        assertSame(UserErrorCodeEnum.ACCOUNT_ALREADY_EXISTS, exception.getErrorCode());
        verify(mapper, never()).updateById(any(UserAccountDO.class));
    }

    @Test
    void updateProfileShouldAllowUnchangedGeneratedAccountWhenOtherFieldsChange() {
        when(mapper.selectById(42L))
                .thenReturn(normalUser(42L, "100042", UserRoleEnum.USER));
        when(mapper.updateById(any(UserAccountDO.class))).thenReturn(1);
        AccountProfileUpdateRequestDTO request = new AccountProfileUpdateRequestDTO();
        request.setUserAccount("100042");
        request.setNickname("新昵称");

        assertTrue(service.updateProfile(42L, request));

        ArgumentCaptor<UserAccountDO> captor = ArgumentCaptor.forClass(UserAccountDO.class);
        verify(mapper).updateById(captor.capture());
        assertNull(captor.getValue().getUserAccount());
        assertEquals("新昵称", captor.getValue().getNickname());
        verify(mapper, never()).selectCount(any(Wrapper.class));
    }

    @Test
    void changePasswordShouldVerifyOldPasswordAndStoreNewHash() {
        UserAccountDO user = normalUser(42L, "zhangsan", UserRoleEnum.USER);
        user.setPasswordHash("old-hash");
        when(mapper.selectOne(any(Wrapper.class), anyBoolean())).thenReturn(user);
        when(passwordEncoder.matches("OldPass1!", "old-hash")).thenReturn(true);
        when(passwordEncoder.encode("NewPass1!")).thenReturn("new-hash");
        when(mapper.updateById(any(UserAccountDO.class))).thenReturn(1);
        ChangePasswordRequestDTO request = new ChangePasswordRequestDTO();
        request.setOldPassword("OldPass1!");
        request.setNewPassword("NewPass1!");
        request.setConfirm("NewPass1!");

        assertTrue(service.changePassword(42L, request));

        ArgumentCaptor<UserAccountDO> captor = ArgumentCaptor.forClass(UserAccountDO.class);
        verify(mapper).updateById(captor.capture());
        assertEquals("new-hash", captor.getValue().getPasswordHash());
    }

    @Test
    void bindPhoneShouldRejectPhoneAlreadyUsedByAnotherAccount() {
        when(mapper.selectById(42L))
                .thenReturn(normalUser(42L, "zhangsan", UserRoleEnum.USER));
        when(mapper.selectCount(any(Wrapper.class))).thenReturn(1L);

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> service.bindPhone(42L, "13812345678")
        );

        assertSame(UserErrorCodeEnum.PHONE_ALREADY_BOUND, exception.getErrorCode());
        verify(mapper, never()).updateById(any(UserAccountDO.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void adminListShouldReturnOnlyTheFrontendManagementView() {
        when(mapper.selectById(1L))
                .thenReturn(normalUser(1L, "admin", UserRoleEnum.ADMIN));
        UserAccountDO row = normalUser(42L, "zhangsan", UserRoleEnum.USER);
        row.setCreatedAt(LocalDateTime.of(2026, 9, 4, 10, 20, 30));
        when(mapper.selectPage(any(Page.class), any(Wrapper.class)))
                .thenAnswer(invocation -> {
                    Page<UserAccountDO> page = invocation.getArgument(0);
                    page.setRecords(Collections.singletonList(row));
                    page.setTotal(1L);
                    return page;
                });

        PageResult<AdminUserVO> result =
                service.listAdminUsers(1L, new AdminUserQueryDTO());

        assertEquals(1L, result.getTotal());
        assertEquals("zhangsan", result.getList().get(0).getUserAccount());
        assertEquals("user", result.getList().get(0).getRole());
        assertEquals("2026-09-04 10:20:30", result.getList().get(0).getCreatedAt());
    }

    @Test
    void roleChangeShouldRequireFreshSuperAdminRoleAndPersistTargetRole() {
        when(mapper.selectById(1L))
                .thenReturn(normalUser(1L, "super", UserRoleEnum.SUPER_ADMIN));
        when(mapper.selectOne(any(Wrapper.class), anyBoolean()))
                .thenReturn(normalUser(42L, "zhangsan", UserRoleEnum.USER));
        when(mapper.updateById(any(UserAccountDO.class))).thenReturn(1);

        assertTrue(service.changeUserRole(1L, "zhangsan", "admin"));

        ArgumentCaptor<UserAccountDO> captor = ArgumentCaptor.forClass(UserAccountDO.class);
        verify(mapper).updateById(captor.capture());
        assertEquals(42L, captor.getValue().getId());
        assertEquals(UserRoleEnum.ADMIN.getCode(), captor.getValue().getRole());
    }

    @Test
    void roleChangeShouldRejectAStaleSessionWhoseDatabaseRoleIsNotSuperAdmin() {
        when(mapper.selectById(1L))
                .thenReturn(normalUser(1L, "formerAdmin", UserRoleEnum.USER));

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> service.changeUserRole(1L, "zhangsan", "admin")
        );

        assertSame(UserErrorCodeEnum.ACCESS_DENIED, exception.getErrorCode());
        verify(mapper, never()).selectOne(any(Wrapper.class), anyBoolean());
    }

    private UserAccountDO normalUser(
            long id, String account, UserRoleEnum role) {
        UserAccountDO user = new UserAccountDO();
        user.setId(id);
        user.setUserAccount(account);
        user.setNickname("测试用户");
        user.setAvatarUrl("https://example.com/avatar.png");
        user.setGender(0);
        user.setStatus(0);
        user.setRole(role.getCode());
        return user;
    }
}
