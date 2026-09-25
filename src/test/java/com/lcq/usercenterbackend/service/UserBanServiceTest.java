package com.lcq.usercenterbackend.service;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.lcq.usercenterbackend.common.exception.BusinessException;
import com.lcq.usercenterbackend.security.UserAuthorizationChangedEvent;
import com.lcq.usercenterbackend.user.dto.BanUserRequestDTO;
import com.lcq.usercenterbackend.user.dto.UnbanUserRequestDTO;
import com.lcq.usercenterbackend.user.error.UserErrorCodeEnum;
import com.lcq.usercenterbackend.user.mapper.UserAccountMapper;
import com.lcq.usercenterbackend.user.mapper.UserBanRecordMapper;
import com.lcq.usercenterbackend.user.model.do_.UserAccountDO;
import com.lcq.usercenterbackend.user.model.do_.UserBanRecordDO;
import com.lcq.usercenterbackend.user.model.enums.BanRecordStatusEnum;
import com.lcq.usercenterbackend.user.model.enums.UserRoleEnum;
import com.lcq.usercenterbackend.user.service.impl.UserBanServiceImpl;
import com.lcq.usercenterbackend.user.vo.BanNoticeVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserBanServiceTest {

    private UserAccountMapper userAccountMapper;
    private UserBanRecordMapper banRecordMapper;
    private ApplicationEventPublisher eventPublisher;
    private UserBanServiceImpl service;

    @BeforeEach
    void setUp() {
        userAccountMapper = mock(UserAccountMapper.class);
        banRecordMapper = mock(UserBanRecordMapper.class);
        eventPublisher = mock(ApplicationEventPublisher.class);
        service = new UserBanServiceImpl(
                userAccountMapper, banRecordMapper, eventPublisher);
    }

    @Test
    void administratorShouldBanOrdinaryUserAndPublishSessionEvent() {
        when(userAccountMapper.selectById(1L))
                .thenReturn(user(1L, "admin", UserRoleEnum.ADMIN, 0));
        when(userAccountMapper.selectOne(any(Wrapper.class)))
                .thenReturn(user(42L, "target", UserRoleEnum.USER, 0));
        when(banRecordMapper.selectLatestActiveByUserId(
                42L, BanRecordStatusEnum.ACTIVE.getCode())).thenReturn(null);
        when(banRecordMapper.insert(any(UserBanRecordDO.class))).thenReturn(1);
        when(userAccountMapper.update(isNull(), any(Wrapper.class))).thenReturn(1);

        BanUserRequestDTO request = new BanUserRequestDTO();
        request.setReason("  发布违规内容  ");
        request.setInternalRemark("  工单 #42  ");
        request.setEndAt(LocalDateTime.now().plusDays(7));

        service.banUser(1L, "target", request);

        ArgumentCaptor<UserBanRecordDO> recordCaptor =
                ArgumentCaptor.forClass(UserBanRecordDO.class);
        verify(banRecordMapper).insert(recordCaptor.capture());
        UserBanRecordDO record = recordCaptor.getValue();
        assertEquals(42L, record.getUserId());
        assertEquals("发布违规内容", record.getReason());
        assertEquals("工单 #42", record.getInternalRemark());
        assertEquals(BanRecordStatusEnum.ACTIVE.getCode(), record.getRecordStatus());
        assertEquals(1L, record.getOperatorId());

        ArgumentCaptor<UserAuthorizationChangedEvent> eventCaptor =
                ArgumentCaptor.forClass(UserAuthorizationChangedEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertEquals("target", eventCaptor.getValue().getUserAccount());
    }

    @Test
    void ordinaryAdministratorCannotBanAnotherAdministrator() {
        when(userAccountMapper.selectById(1L))
                .thenReturn(user(1L, "admin", UserRoleEnum.ADMIN, 0));
        when(userAccountMapper.selectOne(any(Wrapper.class)))
                .thenReturn(user(2L, "admin2", UserRoleEnum.ADMIN, 0));

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> service.banUser(1L, "admin2", permanentBan())
        );

        assertSame(UserErrorCodeEnum.ADMIN_BAN_TARGET_FORBIDDEN,
                exception.getErrorCode());
        verify(banRecordMapper, never()).insert(any(UserBanRecordDO.class));
    }

    @Test
    void superAdministratorShouldBanAdministrator() {
        when(userAccountMapper.selectById(1L))
                .thenReturn(user(1L, "super", UserRoleEnum.SUPER_ADMIN, 0));
        when(userAccountMapper.selectOne(any(Wrapper.class)))
                .thenReturn(user(2L, "admin2", UserRoleEnum.ADMIN, 0));
        when(banRecordMapper.selectLatestActiveByUserId(
                2L, BanRecordStatusEnum.ACTIVE.getCode())).thenReturn(null);
        when(banRecordMapper.insert(any(UserBanRecordDO.class))).thenReturn(1);
        when(userAccountMapper.update(isNull(), any(Wrapper.class))).thenReturn(1);

        service.banUser(1L, "admin2", permanentBan());

        verify(banRecordMapper).insert(any(UserBanRecordDO.class));
    }

    @Test
    void administratorCannotBanSelf() {
        when(userAccountMapper.selectById(1L))
                .thenReturn(user(1L, "admin", UserRoleEnum.ADMIN, 0));
        when(userAccountMapper.selectOne(any(Wrapper.class)))
                .thenReturn(user(1L, "admin", UserRoleEnum.ADMIN, 0));

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> service.banUser(1L, "admin", permanentBan())
        );

        assertSame(UserErrorCodeEnum.ADMIN_BAN_SELF_FORBIDDEN,
                exception.getErrorCode());
    }

    @Test
    void duplicateActiveBanShouldBeRejected() {
        when(userAccountMapper.selectById(1L))
                .thenReturn(user(1L, "admin", UserRoleEnum.ADMIN, 0));
        when(userAccountMapper.selectOne(any(Wrapper.class)))
                .thenReturn(user(42L, "target", UserRoleEnum.USER, 1));
        when(banRecordMapper.selectLatestActiveByUserId(
                42L, BanRecordStatusEnum.ACTIVE.getCode()))
                .thenReturn(activeBan(42L, null));

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> service.banUser(1L, "target", permanentBan())
        );

        assertSame(UserErrorCodeEnum.USER_ALREADY_BANNED, exception.getErrorCode());
    }

    @Test
    void pastEndTimeShouldBeRejected() {
        when(userAccountMapper.selectById(1L))
                .thenReturn(user(1L, "admin", UserRoleEnum.ADMIN, 0));
        when(userAccountMapper.selectOne(any(Wrapper.class)))
                .thenReturn(user(42L, "target", UserRoleEnum.USER, 0));
        BanUserRequestDTO request = permanentBan();
        request.setEndAt(LocalDateTime.now().minusMinutes(1));

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> service.banUser(1L, "target", request)
        );

        assertSame(UserErrorCodeEnum.BAN_END_TIME_INVALID, exception.getErrorCode());
    }

    @Test
    void unbanShouldCloseRecordAndRestoreAccount() {
        when(userAccountMapper.selectById(1L))
                .thenReturn(user(1L, "admin", UserRoleEnum.ADMIN, 0));
        when(userAccountMapper.selectOne(any(Wrapper.class)))
                .thenReturn(user(42L, "target", UserRoleEnum.USER, 1));
        when(banRecordMapper.selectLatestActiveByUserId(
                42L, BanRecordStatusEnum.ACTIVE.getCode()))
                .thenReturn(activeBan(42L, null));
        when(banRecordMapper.revokeActiveRecord(
                eq(100L),
                eq(BanRecordStatusEnum.ACTIVE.getCode()),
                eq(BanRecordStatusEnum.REVOKED.getCode()),
                eq(1L),
                eq("申诉核查通过"),
                any(LocalDateTime.class))).thenReturn(1);
        when(userAccountMapper.update(isNull(), any(Wrapper.class))).thenReturn(1);
        UnbanUserRequestDTO request = new UnbanUserRequestDTO();
        request.setReason("申诉核查通过");

        service.unbanUser(1L, "target", request);

        verify(banRecordMapper).revokeActiveRecord(
                eq(100L),
                eq(BanRecordStatusEnum.ACTIVE.getCode()),
                eq(BanRecordStatusEnum.REVOKED.getCode()),
                eq(1L),
                eq("申诉核查通过"),
                any(LocalDateTime.class));
        verify(userAccountMapper).update(isNull(), any(Wrapper.class));
        verify(eventPublisher).publishEvent(any(UserAuthorizationChangedEvent.class));
    }

    @Test
    void activeBanShouldExposeOnlyPublicNoticeFields() {
        UserBanRecordDO record = activeBan(42L, LocalDateTime.now().plusDays(1));
        record.setInternalRemark("管理员内部备注");
        record.setOperatorId(9L);
        when(banRecordMapper.selectLatestActiveByUserId(
                42L, BanRecordStatusEnum.ACTIVE.getCode())).thenReturn(record);

        BanNoticeVO notice = service.resolveActiveBan(42L);

        assertEquals("违反社区规则", notice.getReason());
        assertFalse(notice.isPermanent());
        assertTrue(notice.getEndAt().isAfter(LocalDateTime.now()));
    }

    @Test
    void expiredBanShouldRestoreAccountAndReturnNoNotice() {
        when(banRecordMapper.selectLatestActiveByUserId(
                42L, BanRecordStatusEnum.ACTIVE.getCode()))
                .thenReturn(activeBan(42L, LocalDateTime.now().minusMinutes(1)));
        when(banRecordMapper.expireActiveRecord(
                100L,
                BanRecordStatusEnum.ACTIVE.getCode(),
                BanRecordStatusEnum.EXPIRED.getCode())).thenReturn(1);
        when(userAccountMapper.update(isNull(), any(Wrapper.class))).thenReturn(1);

        BanNoticeVO notice = service.resolveActiveBan(42L);

        assertNull(notice);
        verify(banRecordMapper).expireActiveRecord(
                100L,
                BanRecordStatusEnum.ACTIVE.getCode(),
                BanRecordStatusEnum.EXPIRED.getCode());
        verify(userAccountMapper).update(isNull(), any(Wrapper.class));
    }

    private BanUserRequestDTO permanentBan() {
        BanUserRequestDTO request = new BanUserRequestDTO();
        request.setReason("违反社区规则");
        return request;
    }

    private UserAccountDO user(
            long id, String account, UserRoleEnum role, int status) {
        UserAccountDO user = new UserAccountDO();
        user.setId(id);
        user.setUserAccount(account);
        user.setRole(role.getCode());
        user.setStatus(status);
        return user;
    }

    private UserBanRecordDO activeBan(long userId, LocalDateTime endAt) {
        UserBanRecordDO record = new UserBanRecordDO();
        record.setId(100L);
        record.setUserId(userId);
        record.setReason("违反社区规则");
        record.setStartAt(LocalDateTime.now().minusDays(1));
        record.setEndAt(endAt);
        record.setRecordStatus(BanRecordStatusEnum.ACTIVE.getCode());
        return record;
    }
}
