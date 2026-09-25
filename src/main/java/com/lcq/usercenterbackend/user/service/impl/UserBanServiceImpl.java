package com.lcq.usercenterbackend.user.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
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
import com.lcq.usercenterbackend.user.service.UserBanService;
import com.lcq.usercenterbackend.user.vo.AdminBanRecordVO;
import com.lcq.usercenterbackend.user.vo.BanNoticeVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

/** 账号封禁业务实现。 */
@Slf4j
@Service
public class UserBanServiceImpl implements UserBanService {

    private static final int NORMAL_STATUS = 0;
    private static final int DISABLED_STATUS = 1;

    private final UserAccountMapper userAccountMapper;
    private final UserBanRecordMapper userBanRecordMapper;
    private final ApplicationEventPublisher eventPublisher;

    public UserBanServiceImpl(
            UserAccountMapper userAccountMapper,
            UserBanRecordMapper userBanRecordMapper,
            ApplicationEventPublisher eventPublisher) {
        this.userAccountMapper = userAccountMapper;
        this.userBanRecordMapper = userBanRecordMapper;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void banUser(
            long operatorUserId, String targetAccount, BanUserRequestDTO request) {
        Operator operator = requireOperator(operatorUserId);
        UserAccountDO target = requireTarget(targetAccount);
        requireCanManage(operator, target);

        LocalDateTime now = LocalDateTime.now();
        if (request == null || !StringUtils.hasText(request.getReason())) {
            throw new BusinessException(
                    com.lcq.usercenterbackend.common.error.CommonErrorCodeEnum.PARAM_ERROR,
                    "封禁原因不能为空"
            );
        }
        if (request.getEndAt() != null && !request.getEndAt().isAfter(now)) {
            throw new BusinessException(UserErrorCodeEnum.BAN_END_TIME_INVALID);
        }

        UserBanRecordDO activeBan = findActiveBan(target.getId());
        if (activeBan != null) {
            if (isExpired(activeBan, now)) {
                expireBan(activeBan, now);
                target.setStatus(NORMAL_STATUS);
            } else {
                throw new BusinessException(UserErrorCodeEnum.USER_ALREADY_BANNED);
            }
        }
        if (!Integer.valueOf(NORMAL_STATUS).equals(target.getStatus())) {
            throw new BusinessException(UserErrorCodeEnum.ADMIN_BAN_TARGET_UNAVAILABLE);
        }

        UserBanRecordDO record = new UserBanRecordDO();
        record.setUserId(target.getId());
        record.setReason(request.getReason().trim());
        record.setInternalRemark(trimToNull(request.getInternalRemark()));
        record.setStartAt(now);
        record.setEndAt(request.getEndAt());
        record.setRecordStatus(BanRecordStatusEnum.ACTIVE.getCode());
        record.setOperatorId(operator.userId);
        if (userBanRecordMapper.insert(record) != 1) {
            throw new BusinessException(UserErrorCodeEnum.USER_BAN_FAILED);
        }

        int updated = userAccountMapper.update(
                null,
                new LambdaUpdateWrapper<UserAccountDO>()
                        .eq(UserAccountDO::getId, target.getId())
                        .eq(UserAccountDO::getStatus, NORMAL_STATUS)
                        .set(UserAccountDO::getStatus, DISABLED_STATUS)
        );
        if (updated != 1) {
            throw new BusinessException(UserErrorCodeEnum.USER_BAN_FAILED);
        }

        eventPublisher.publishEvent(
                new UserAuthorizationChangedEvent(target.getUserAccount()));
        log.info("用户已封禁，operatorId={}，targetUserId={}，endAt={}",
                operator.userId, target.getId(), request.getEndAt());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void unbanUser(
            long operatorUserId, String targetAccount, UnbanUserRequestDTO request) {
        Operator operator = requireOperator(operatorUserId);
        UserAccountDO target = requireTarget(targetAccount);
        requireCanManage(operator, target);
        if (request == null || !StringUtils.hasText(request.getReason())) {
            throw new BusinessException(
                    com.lcq.usercenterbackend.common.error.CommonErrorCodeEnum.PARAM_ERROR,
                    "解封原因不能为空"
            );
        }

        LocalDateTime now = LocalDateTime.now();
        UserBanRecordDO activeBan = findActiveBan(target.getId());
        if (activeBan == null) {
            throw new BusinessException(UserErrorCodeEnum.ACTIVE_BAN_NOT_FOUND);
        }
        if (isExpired(activeBan, now)) {
            expireBan(activeBan, now);
            eventPublisher.publishEvent(
                    new UserAuthorizationChangedEvent(target.getUserAccount()));
            return;
        }

        int recordUpdated = userBanRecordMapper.revokeActiveRecord(
                activeBan.getId(),
                BanRecordStatusEnum.ACTIVE.getCode(),
                BanRecordStatusEnum.REVOKED.getCode(),
                operator.userId,
                request.getReason().trim(),
                now
        );
        int accountUpdated = userAccountMapper.update(
                null,
                new LambdaUpdateWrapper<UserAccountDO>()
                        .eq(UserAccountDO::getId, target.getId())
                        .eq(UserAccountDO::getStatus, DISABLED_STATUS)
                        .set(UserAccountDO::getStatus, NORMAL_STATUS)
        );
        if (recordUpdated != 1 || accountUpdated != 1) {
            throw new BusinessException(UserErrorCodeEnum.USER_UNBAN_FAILED);
        }

        eventPublisher.publishEvent(
                new UserAuthorizationChangedEvent(target.getUserAccount()));
        log.info("用户已解封，operatorId={}，targetUserId={}",
                operator.userId, target.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<AdminBanRecordVO> listBanRecords(
            long operatorUserId, String targetAccount) {
        Operator operator = requireOperator(operatorUserId);
        UserAccountDO target = requireTarget(targetAccount);
        requireCanManage(operator, target);

        UserBanRecordDO activeBan = findActiveBan(target.getId());
        LocalDateTime now = LocalDateTime.now();
        if (activeBan != null && isExpired(activeBan, now)) {
            expireBan(activeBan, now);
        }

        return userBanRecordMapper.selectHistoryByUserId(target.getId()).stream()
                .map(this::toAdminVO)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public BanNoticeVO resolveActiveBan(long userId) {
        UserBanRecordDO activeBan = findActiveBan(userId);
        if (activeBan == null) {
            return null;
        }
        LocalDateTime now = LocalDateTime.now();
        if (isExpired(activeBan, now)) {
            expireBan(activeBan, now);
            return null;
        }
        return new BanNoticeVO(
                activeBan.getReason(),
                activeBan.getStartAt(),
                activeBan.getEndAt(),
                activeBan.getEndAt() == null
        );
    }

    private Operator requireOperator(long operatorUserId) {
        UserAccountDO operator = userAccountMapper.selectById(operatorUserId);
        if (operator == null || !Integer.valueOf(NORMAL_STATUS).equals(operator.getStatus())) {
            throw new BusinessException(UserErrorCodeEnum.ACCESS_DENIED);
        }
        UserRoleEnum role = UserRoleEnum.fromCode(operator.getRole())
                .filter(value -> value == UserRoleEnum.ADMIN
                        || value == UserRoleEnum.SUPER_ADMIN)
                .orElseThrow(() -> new BusinessException(UserErrorCodeEnum.ACCESS_DENIED));
        return new Operator(operatorUserId, role);
    }

    private UserAccountDO requireTarget(String targetAccount) {
        if (!StringUtils.hasText(targetAccount)) {
            throw new BusinessException(UserErrorCodeEnum.ADMIN_TARGET_NOT_FOUND);
        }
        LambdaQueryWrapper<UserAccountDO> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(UserAccountDO::getUserAccount, targetAccount.trim());
        UserAccountDO target = userAccountMapper.selectOne(wrapper);
        if (target == null) {
            throw new BusinessException(UserErrorCodeEnum.ADMIN_TARGET_NOT_FOUND);
        }
        return target;
    }

    private void requireCanManage(Operator operator, UserAccountDO target) {
        if (target.getId().equals(operator.userId)) {
            throw new BusinessException(UserErrorCodeEnum.ADMIN_BAN_SELF_FORBIDDEN);
        }
        UserRoleEnum targetRole = UserRoleEnum.fromCode(target.getRole())
                .orElseThrow(() ->
                        new BusinessException(UserErrorCodeEnum.ADMIN_BAN_TARGET_FORBIDDEN));
        if (targetRole == UserRoleEnum.SUPER_ADMIN
                || (operator.role == UserRoleEnum.ADMIN
                && targetRole != UserRoleEnum.USER)) {
            throw new BusinessException(UserErrorCodeEnum.ADMIN_BAN_TARGET_FORBIDDEN);
        }
    }

    private UserBanRecordDO findActiveBan(long userId) {
        return userBanRecordMapper.selectLatestActiveByUserId(
                userId, BanRecordStatusEnum.ACTIVE.getCode());
    }

    private void expireBan(UserBanRecordDO activeBan, LocalDateTime now) {
        int recordUpdated = userBanRecordMapper.expireActiveRecord(
                activeBan.getId(),
                BanRecordStatusEnum.ACTIVE.getCode(),
                BanRecordStatusEnum.EXPIRED.getCode()
        );
        if (recordUpdated == 0) {
            return;
        }
        userAccountMapper.update(
                null,
                new LambdaUpdateWrapper<UserAccountDO>()
                        .eq(UserAccountDO::getId, activeBan.getUserId())
                        .eq(UserAccountDO::getStatus, DISABLED_STATUS)
                        .set(UserAccountDO::getStatus, NORMAL_STATUS)
        );
        log.info("临时封禁已到期，targetUserId={}，expiredAt={}",
                activeBan.getUserId(), now);
    }

    private boolean isExpired(UserBanRecordDO record, LocalDateTime now) {
        return record.getEndAt() != null && !record.getEndAt().isAfter(now);
    }

    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private AdminBanRecordVO toAdminVO(UserBanRecordDO record) {
        String status = BanRecordStatusEnum.fromCode(record.getRecordStatus())
                .map(BanRecordStatusEnum::getValue)
                .orElse("unknown");
        return new AdminBanRecordVO(
                record.getId(),
                record.getReason(),
                record.getInternalRemark(),
                record.getStartAt(),
                record.getEndAt(),
                status,
                record.getOperatorId(),
                record.getRevokedBy(),
                record.getRevokedReason(),
                record.getRevokedAt(),
                record.getCreatedAt()
        );
    }

    private static final class Operator {
        private final long userId;
        private final UserRoleEnum role;

        private Operator(long userId, UserRoleEnum role) {
            this.userId = userId;
            this.role = role;
        }
    }
}
