package com.lcq.usercenterbackend.service;

import org.springframework.boot.test.mock.mockito.MockBean;
import com.lcq.usercenterbackend.mail.RegistrationEmailVerificationService;
import com.lcq.usercenterbackend.user.dto.BanUserRequestDTO;
import com.lcq.usercenterbackend.user.dto.RegisterResultDTO;
import com.lcq.usercenterbackend.user.dto.UnbanUserRequestDTO;
import com.lcq.usercenterbackend.user.exception.AccountBannedException;
import com.lcq.usercenterbackend.user.mapper.UserBanRecordMapper;
import com.lcq.usercenterbackend.user.model.do_.UserAccountDO;
import com.lcq.usercenterbackend.user.model.do_.UserBanRecordDO;
import com.lcq.usercenterbackend.user.model.enums.BanRecordStatusEnum;
import com.lcq.usercenterbackend.user.model.enums.UserRoleEnum;
import com.lcq.usercenterbackend.user.service.UserAccountService;
import com.lcq.usercenterbackend.user.service.UserBanService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.Resource;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static com.lcq.usercenterbackend.service.RegistrationRequests.registration;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
@Transactional
class UserBanServiceIntegrationTest {

    @MockBean
    private RegistrationEmailVerificationService emailVerification;

    private static final String PASSWORD = "Passw0rd!";

    @Resource
    private UserAccountService userAccountService;

    @Resource
    private UserBanService userBanService;

    @Resource
    private UserBanRecordMapper banRecordMapper;

    @Test
    void banLoginAndUnbanShouldCompleteTheDatabaseFlow() {
        RegisterResultDTO operator = register("op");
        RegisterResultDTO target = register("target");
        UserAccountDO roleUpdate = new UserAccountDO();
        roleUpdate.setId(operator.getUserId());
        roleUpdate.setRole(UserRoleEnum.ADMIN.getCode());
        userAccountService.updateById(roleUpdate);

        BanUserRequestDTO banRequest = new BanUserRequestDTO();
        banRequest.setReason("发布违规内容");
        banRequest.setInternalRemark("集成测试记录");
        banRequest.setEndAt(LocalDateTime.now().plusDays(7));
        userBanService.banUser(
                operator.getUserId(), target.getUserAccount(), banRequest);

        assertEquals(1, userAccountService.getById(target.getUserId()).getStatus());
        AccountBannedException loginException = assertThrows(
                AccountBannedException.class,
                () -> userAccountService.login(target.getUserAccount(), PASSWORD)
        );
        assertEquals("发布违规内容", loginException.getBanNotice().getReason());

        UserBanRecordDO activeRecord = banRecordMapper.selectLatestActiveByUserId(
                target.getUserId(), BanRecordStatusEnum.ACTIVE.getCode());
        assertEquals("集成测试记录", activeRecord.getInternalRemark());

        List<UserBanRecordDO> history =
                banRecordMapper.selectHistoryByUserId(target.getUserId());
        assertEquals(1, history.size());
        assertEquals(activeRecord.getId(), history.get(0).getId());

        UnbanUserRequestDTO unbanRequest = new UnbanUserRequestDTO();
        unbanRequest.setReason("申诉核查通过");
        userBanService.unbanUser(
                operator.getUserId(), target.getUserAccount(), unbanRequest);

        assertEquals(0, userAccountService.getById(target.getUserId()).getStatus());
        UserBanRecordDO closedRecord = banRecordMapper.selectById(activeRecord.getId());
        assertEquals(BanRecordStatusEnum.REVOKED.getCode(),
                closedRecord.getRecordStatus());
        assertEquals("申诉核查通过", closedRecord.getRevokedReason());
    }

    @Test
    void expiredBanShouldBeArchivedThroughXmlMapper() {
        RegisterResultDTO target = register("expired");
        UserAccountDO statusUpdate = new UserAccountDO();
        statusUpdate.setId(target.getUserId());
        statusUpdate.setStatus(1);
        userAccountService.updateById(statusUpdate);

        UserBanRecordDO record = new UserBanRecordDO();
        record.setUserId(target.getUserId());
        record.setReason("临时封禁测试");
        record.setStartAt(LocalDateTime.now().minusDays(2));
        record.setEndAt(LocalDateTime.now().minusDays(1));
        record.setRecordStatus(BanRecordStatusEnum.ACTIVE.getCode());
        record.setOperatorId(target.getUserId());
        assertEquals(1, banRecordMapper.insert(record));

        assertNull(userBanService.resolveActiveBan(target.getUserId()));
        assertEquals(0, userAccountService.getById(target.getUserId()).getStatus());
        assertEquals(BanRecordStatusEnum.EXPIRED.getCode(),
                banRecordMapper.selectById(record.getId()).getRecordStatus());
    }

    private RegisterResultDTO register(String prefix) {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        return userAccountService.register(registration(
                prefix + suffix, prefix + "用户", PASSWORD, PASSWORD));
    }
}
