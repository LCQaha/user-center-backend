package com.lcq.usercenterbackend.user.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.lcq.usercenterbackend.common.PageResult;
import com.lcq.usercenterbackend.common.error.CommonErrorCodeEnum;
import com.lcq.usercenterbackend.common.exception.BusinessException;
import com.lcq.usercenterbackend.mail.RegistrationEmailAddress;
import com.lcq.usercenterbackend.mail.RegistrationEmailVerificationService.Issue;
import com.lcq.usercenterbackend.mail.MailErrorCode;
import com.lcq.usercenterbackend.security.PasswordResetEvent;
import com.lcq.usercenterbackend.security.EmailChangedEvent;
import com.lcq.usercenterbackend.user.dto.BindEmailRequestDTO;
import com.lcq.usercenterbackend.user.dto.ResetPasswordRequestDTO;
import org.springframework.context.ApplicationEventPublisher;
import com.lcq.usercenterbackend.mail.RegistrationEmailVerificationService;
import com.lcq.usercenterbackend.user.dto.UserRegisterRequestDTO;
import com.lcq.usercenterbackend.user.dto.CurrentUserDTO;
import com.lcq.usercenterbackend.user.dto.AccountProfileUpdateRequestDTO;
import com.lcq.usercenterbackend.user.dto.AdminUserQueryDTO;
import com.lcq.usercenterbackend.user.dto.ChangePasswordRequestDTO;
import com.lcq.usercenterbackend.user.dto.LoginResultDTO;
import com.lcq.usercenterbackend.user.dto.RegisterResultDTO;
import com.lcq.usercenterbackend.user.dto.UserSearchRequestDTO;
import com.lcq.usercenterbackend.user.error.UserErrorCodeEnum;
import com.lcq.usercenterbackend.user.model.enums.UserRoleEnum;
import com.lcq.usercenterbackend.user.model.do_.UserAccountDO;
import com.lcq.usercenterbackend.user.mapper.UserAccountMapper;
import com.lcq.usercenterbackend.user.service.UserAccountService;
import com.lcq.usercenterbackend.user.service.UserBanService;
import com.lcq.usercenterbackend.user.exception.AccountBannedException;
import com.lcq.usercenterbackend.user.vo.BanNoticeVO;
import com.lcq.usercenterbackend.user.vo.PublicUserVO;
import com.lcq.usercenterbackend.user.vo.AccountProfileVO;
import com.lcq.usercenterbackend.user.vo.AdminUserVO;
import lombok.extern.slf4j.Slf4j;
import org.apache.ibatis.exceptions.TooManyResultsException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 针对表【user_account（用户账户表）】的数据库操作 Service 实现。
 */
@Slf4j
@Service
public class UserAccountServiceImpl extends ServiceImpl<UserAccountMapper, UserAccountDO>
        implements UserAccountService {

    /** 自定义账号以字母开头，只允许字母、数字、下划线，长度为 4～20。 */
    private static final Pattern CUSTOM_ACCOUNT_PATTERN =
            Pattern.compile("^[a-zA-Z][a-zA-Z0-9_]{3,19}$");
    /** 默认账号为数字形式，最短为 100001。 */
    private static final Pattern DEFAULT_ACCOUNT_PATTERN =
            Pattern.compile("^[0-9]{6,19}$");

    private static final long DEFAULT_ACCOUNT_OFFSET = 100_000L;
    private static final String TEMPORARY_ACCOUNT_PREFIX = "tmp_";
    private static final int MIN_PASSWORD_LENGTH = 8;
    private static final int MAX_NICKNAME_LENGTH = 30;
    // BCrypt只能处理前72字节
    private static final int MAX_BCRYPT_PASSWORD_BYTES = 72;
    private static final int DEFAULT_GENDER = 0;
    private static final int NORMAL_STATUS = 0;
    private static final int DISABLED_STATUS = 1;
    private static final int CANCELLED_STATUS = 2;
    /** 永久注销确认词，前端表单要求输入该固定值。 */
    private static final String DELETE_CONFIRMATION_WORD = "DELETE";

    private final PasswordEncoder passwordEncoder;
    private final UserBanService userBanService;
    private final RegistrationEmailVerificationService emailVerification;
    private final ApplicationEventPublisher events;

    private static final long DEFAULT_PAGE = 1L;
    private static final long DEFAULT_PAGE_SIZE = 10L;
    private static final long MAX_PAGE_SIZE = 20L;
    private static final int MAX_AVATAR_URL_LENGTH = 2048;
    private static final int MAX_EMAIL_LENGTH = 254;
    private static final Pattern PHONE_PATTERN = Pattern.compile("^1\\d{10}$");
    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    private static final Set<Integer> VALID_GENDERS = Set.of(0, 1, 2);
    private static final Set<Integer> VALID_STATUSES = Set.of(0, 1, 2);
    private static final DateTimeFormatter RESPONSE_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public UserAccountServiceImpl(
            PasswordEncoder passwordEncoder, UserBanService userBanService,
            RegistrationEmailVerificationService emailVerification, ApplicationEventPublisher events) {
        this.passwordEncoder = passwordEncoder;
        this.userBanService = userBanService;
        this.emailVerification = emailVerification;
        this.events = events;
    }

    @Transactional(rollbackFor = Exception.class)
    @Override
    public RegisterResultDTO register(UserRegisterRequestDTO request) {
        String userAccount = request.getUsername();
        String nickname = request.getNickname();
        String password = request.getPassword();
        String confirmPassword = request.getConfirm();
        if (!StringUtils.hasText(password)
                || !StringUtils.hasText(confirmPassword)) {
            throw new BusinessException(
                    CommonErrorCodeEnum.PARAM_ERROR,
                    "密码和确认密码不能为空"
            );
        }

        // 昵称必填：去除首尾空白后长度须为 1～30 个字符。
        String trimmedNickname = nickname == null ? null : nickname.trim();
        if (!StringUtils.hasText(trimmedNickname)) {
            throw new BusinessException(UserErrorCodeEnum.NICKNAME_EMPTY);
        }
        if (trimmedNickname.length() > MAX_NICKNAME_LENGTH) {
            throw new BusinessException(UserErrorCodeEnum.NICKNAME_TOO_LONG);
        }

        // 有输入时使用自定义账号；null、空字符串和纯空白均表示使用默认账号。
        boolean customAccount = StringUtils.hasText(userAccount);
        String account = customAccount ? userAccount.trim() : null;
        if (customAccount && !CUSTOM_ACCOUNT_PATTERN.matcher(account).matches()) {
            throw new BusinessException(UserErrorCodeEnum.ACCOUNT_FORMAT_INVALID);
        }

        // 密码规则校验：同时满足业务长度要求和 BCrypt 的 72 字节上限。
        int passwordBytes = password.getBytes(StandardCharsets.UTF_8).length;
        if (password.length() < MIN_PASSWORD_LENGTH) {
            throw new BusinessException(UserErrorCodeEnum.PASSWORD_TOO_SHORT);
        }
        if (passwordBytes > MAX_BCRYPT_PASSWORD_BYTES) {
            throw new BusinessException(UserErrorCodeEnum.PASSWORD_TOO_LONG);
        }
        if (!password.equals(confirmPassword)) {
            throw new BusinessException(UserErrorCodeEnum.PASSWORD_MISMATCH);
        }

        // 重复账号预检查可以减少无效插入；并发注册仍由数据库唯一索引最终兜底。
        if (customAccount) {
            LambdaQueryWrapper<UserAccountDO> queryWrapper = new LambdaQueryWrapper<>();
            queryWrapper.eq(UserAccountDO::getUserAccount, account);
            if (count(queryWrapper) > 0) {
                throw new BusinessException(UserErrorCodeEnum.ACCOUNT_ALREADY_EXISTS);
            }
        }

        String email = RegistrationEmailAddress.normalize(request.getEmail());
        emailVerification.consume(email, request.getIssueId(), request.getCode());
        if (baseMapper.isEmailClaimedByOther(email, null)) {
            throw new BusinessException(UserErrorCodeEnum.REGISTRATION_CONFLICT);
        }

        // 默认账号依赖自增 ID。首次插入使用事务内不可见的随机临时账号，
        // 拿到 ID 后立即更新为最终账号；任一步失败都会回滚。
        if (!customAccount) {
            account = createTemporaryAccount();
        }
        UserAccountDO user = new UserAccountDO();
        user.setUserAccount(account);
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setNickname(trimmedNickname);
        user.setGender(DEFAULT_GENDER);
        user.setStatus(NORMAL_STATUS);
        user.setRole(UserRoleEnum.USER.getCode());
        user.setAvatarUrl(buildAvatarUrl(trimmedNickname));

        try {
            boolean saved = save(user);
            if (!saved || user.getId() == null) {
                log.error("注册失败：用户保存失败，账号：{}", account);
                throw new BusinessException(UserErrorCodeEnum.USER_SAVE_FAILED);
            }

            if (!baseMapper.claimEmail(user.getId(), email)) {
                throw new BusinessException(UserErrorCodeEnum.REGISTRATION_CONFLICT);
            }

            // 默认账号依赖自增 ID：拿到 ID 后仅回填最终登录账号；
            // 昵称与头像在插入时已按用户提供的昵称生成，无需再次覆盖。
            if (!customAccount) {
                account = String.valueOf(Math.addExact(user.getId(), DEFAULT_ACCOUNT_OFFSET));
                UserAccountDO accountUpdate = new UserAccountDO();
                accountUpdate.setId(user.getId());
                accountUpdate.setUserAccount(account);
                if (!updateById(accountUpdate)) {
                    log.error("注册失败：默认账号更新失败，用户 ID：{}", user.getId());
                    throw new BusinessException(UserErrorCodeEnum.USER_SAVE_FAILED);
                }
            }
        } catch (DuplicateKeyException exception) {
            // 并发注册或换绑时，账号和当前邮箱的唯一索引会拒绝冲突写入。
            throw new BusinessException(UserErrorCodeEnum.REGISTRATION_CONFLICT);
        }

        log.info("注册成功，用户 ID：{}，账号：{}", user.getId(), account);
        return new RegisterResultDTO(user.getId(), account);
    }

    @Transactional(rollbackFor = Exception.class)
    @Override
    public LoginResultDTO login(String identifier, String password) {
        if (!StringUtils.hasText(identifier) || !StringUtils.hasText(password)) {
            throw new BusinessException(
                    CommonErrorCodeEnum.PARAM_ERROR,
                    "请填写账号或邮箱，并输入密码"
            );
        }

        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_BCRYPT_PASSWORD_BYTES) {
            throw new BusinessException(UserErrorCodeEnum.ACCOUNT_OR_PASSWORD_INVALID);
        }

        String loginName = identifier.trim();
        String loginEmail = null;
        LambdaQueryWrapper<UserAccountDO> queryWrapper = new LambdaQueryWrapper<>();
        if (isLoginAccountFormatValid(loginName)) {
            queryWrapper.eq(UserAccountDO::getUserAccount, loginName);
        } else if (loginName.length() <= MAX_EMAIL_LENGTH && EMAIL_PATTERN.matcher(loginName).matches()) {
            loginEmail = loginName.toLowerCase(Locale.ROOT);
            queryWrapper.eq(UserAccountDO::getEmail, loginEmail);
        } else {
            throw new BusinessException(UserErrorCodeEnum.ACCOUNT_OR_PASSWORD_INVALID);
        }
        UserAccountDO user;
        try {
            // 将密码校验与登录会话登记串行化，避免并发重置后旧密码仍能创建会话。
            user = getOne(queryWrapper.last("FOR UPDATE"));
        } catch (TooManyResultsException exception) {
            log.error("登录失败：匹配到多条用户记录", exception);
            throw new BusinessException(UserErrorCodeEnum.ACCOUNT_UNAVAILABLE);
        }

        // 邮箱索引的排序规则会忽略重音，命中的记录仍需与输入的邮箱逐字匹配。
        if (user == null
                || (loginEmail != null && !matchesEmail(user, loginEmail))
                || !StringUtils.hasText(user.getPasswordHash())
                || !passwordEncoder.matches(password, user.getPasswordHash())) {
            throw new BusinessException(UserErrorCodeEnum.ACCOUNT_OR_PASSWORD_INVALID);
        }

        // 凭证通过后再判断账号是否具备登录资格。
        validateAccountStatus(user);
        String access = validateAndGetAccess(user);

        // 最后登录时间写入成功后，才认为本次登录完整成功。
        if (!updateLastLoginTime(user.getId())) {
            log.error("登录失败：最后登录时间更新失败，用户 ID：{}", user.getId());
            throw new BusinessException(UserErrorCodeEnum.LOGIN_TIME_UPDATE_FAILED);
        }

        log.info("登录成功，用户 ID：{}", user.getId());
        return new LoginResultDTO(user.getId(), access);
    }

    @Override
    public CurrentUserDTO getCurrentUser(long userId) {
        UserAccountDO user = getById(userId);
        if (user == null) {
            throw new BusinessException(UserErrorCodeEnum.NOT_LOGGED_IN);
        }

        validateAccountStatus(user);
        String access = validateAndGetAccess(user);
        return new CurrentUserDTO(
                user.getId(),
                user.getUserAccount(),
                user.getNickname(),
                user.getAvatarUrl(),
                access
        );
    }

    @Transactional(rollbackFor = Exception.class)
    @Override
    public boolean updateLastLoginTime(long userId) {
        UserAccountDO user = new UserAccountDO();
        user.setId(userId);
        user.setLastLoginAt(LocalDateTime.now());
        return updateById(user);
    }


    @Transactional(rollbackFor = Exception.class)
    @Override
    public boolean deleteUser(long userId, String rawPassword, String confirmation) {
        // 1. 固定确认词校验：前端要求输入 DELETE，防止误触或脚本直接调用。
        if (!DELETE_CONFIRMATION_WORD.equals(confirmation)) {
            throw new BusinessException(UserErrorCodeEnum.DELETE_CONFIRMATION_INVALID);
        }

        // 2. 当前密码必填，缺省按确认信息不完整处理。
        if (!StringUtils.hasText(rawPassword)) {
            throw new BusinessException(
                    UserErrorCodeEnum.DELETE_CONFIRMATION_INVALID,
                    "当前密码不能为空"
            );
        }

        // 3. 存在性校验：getById 会自动带 @TableLogic 的 deleted_at IS NULL 过滤
        UserAccountDO user = getById(userId);
        if (user == null) {
            throw new BusinessException(UserErrorCodeEnum.NOT_LOGGED_IN);
        }

        // 4. 当前密码确权：与登录使用同一把 BCrypt 校验，不匹配即拒绝注销。
        if (!StringUtils.hasText(user.getPasswordHash())
                || !passwordEncoder.matches(rawPassword, user.getPasswordHash())) {
            log.warn("注销失败：当前密码不匹配，用户 ID：{}", userId);
            throw new BusinessException(UserErrorCodeEnum.DELETE_PASSWORD_INVALID);
        }

        // 5. @TableLogic 生效，实际执行：
        // UPDATE user_account SET deleted_at = now() WHERE id = ? AND deleted_at IS NULL
        if (!removeById(userId)) {
            log.error("注销失败：用户 ID：{}", userId);
            throw new BusinessException(UserErrorCodeEnum.USER_DELETE_FAILED);
        }

        log.info("注销成功，用户 ID：{}，账号：{}", userId, user.getUserAccount());
        return true;
    }

    @Override
    public PageResult<PublicUserVO> searchUsers(UserSearchRequestDTO request) {
        long current = request.getCurrent() == null || request.getCurrent() < 1L
                ? DEFAULT_PAGE : request.getCurrent();
        long pageSize = request.getPageSize() == null || request.getPageSize() < 1L
                ? DEFAULT_PAGE_SIZE : request.getPageSize();
        if (pageSize > MAX_PAGE_SIZE) {
            throw new BusinessException(
                    CommonErrorCodeEnum.PARAM_ERROR,
                    "pageSize 不能超过 20"
            );
        }

        // userid 参数对应 user_account 表的 user_account 字段（登录账号），
        // 作为精确查询条件，只去除首尾空白。
        String account = StringUtils.hasText(request.getUserid())
                ? request.getUserid().trim() : null;

        String nickname = StringUtils.hasText(request.getNickname())
                ? request.getNickname().trim() : null;

        // 空条件不查询：至少提供一个过滤条件才执行搜索。既避免空查询返回全量用户
        // （防止登录用户枚举全库账号），也避免每次空翻页都触发一次全表 COUNT。
        if (account == null && nickname == null) {
            return new PageResult<>(Collections.emptyList(), 0L);
        }

        Page<UserAccountDO> page = new Page<>(current, pageSize);
        LambdaQueryWrapper<UserAccountDO> queryWrapper = new LambdaQueryWrapper<>();
        // 安全红线：只查公开三列，passwordHash/phone/email 永不出库。
        queryWrapper
                .select(UserAccountDO::getUserAccount,
                        UserAccountDO::getNickname,
                        UserAccountDO::getAvatarUrl)
                .eq(account != null, UserAccountDO::getUserAccount, account)
                .like(nickname != null,
                        UserAccountDO::getNickname, nickname)
                .orderByDesc(UserAccountDO::getId);

        // @TableLogic 的 deleted_at IS NULL 会自动带上，已注销用户不会出现。
        Page<UserAccountDO> result = page(page, queryWrapper);

        List<PublicUserVO> voList = result.getRecords().stream()
                .map(user -> new PublicUserVO(
                        user.getUserAccount(), user.getNickname(), user.getAvatarUrl()))
                .collect(Collectors.toList());
        return new PageResult<>(voList, result.getTotal());
    }

    @Override
    public AccountProfileVO getAccountProfile(long userId) {
        UserAccountDO user = getActiveUser(userId);
        return new AccountProfileVO(
                user.getUserAccount(),
                user.getNickname(),
                user.getAvatarUrl(),
                validateAndGetAccess(user),
                user.getGender(),
                user.getStatus(),
                user.getPhone(),
                user.getEmail(),
                formatTime(user.getCreatedAt()),
                formatTime(user.getLastLoginAt())
        );
    }

    @Transactional(rollbackFor = Exception.class)
    @Override
    public boolean updateProfile(long userId, AccountProfileUpdateRequestDTO request) {
        if (request == null || (request.getUserAccount() == null
                && request.getNickname() == null
                && request.getGender() == null
                && request.getAvatarUrl() == null)) {
            throw new BusinessException(UserErrorCodeEnum.PROFILE_UPDATE_EMPTY);
        }
        UserAccountDO currentUser = getActiveUser(userId);

        UserAccountDO update = new UserAccountDO();
        update.setId(userId);
        boolean changed = false;

        if (request.getUserAccount() != null) {
            String account = request.getUserAccount().trim();
            if (!Objects.equals(account, currentUser.getUserAccount())) {
                if (!CUSTOM_ACCOUNT_PATTERN.matcher(account).matches()) {
                    throw new BusinessException(UserErrorCodeEnum.ACCOUNT_FORMAT_INVALID);
                }
                LambdaQueryWrapper<UserAccountDO> accountQuery = new LambdaQueryWrapper<>();
                accountQuery.eq(UserAccountDO::getUserAccount, account)
                        .ne(UserAccountDO::getId, userId);
                if (count(accountQuery) > 0) {
                    throw new BusinessException(UserErrorCodeEnum.ACCOUNT_ALREADY_EXISTS);
                }
                update.setUserAccount(account);
                changed = true;
            }
        }

        if (request.getNickname() != null) {
            String nickname = request.getNickname().trim();
            if (!StringUtils.hasText(nickname)) {
                throw new BusinessException(UserErrorCodeEnum.NICKNAME_EMPTY);
            }
            if (nickname.length() > MAX_NICKNAME_LENGTH) {
                throw new BusinessException(UserErrorCodeEnum.NICKNAME_TOO_LONG);
            }
            if (!Objects.equals(nickname, currentUser.getNickname())) {
                update.setNickname(nickname);
                changed = true;
            }
        }

        if (request.getGender() != null) {
            if (!VALID_GENDERS.contains(request.getGender())) {
                throw new BusinessException(UserErrorCodeEnum.GENDER_INVALID);
            }
            if (!Objects.equals(request.getGender(), currentUser.getGender())) {
                update.setGender(request.getGender());
                changed = true;
            }
        }

        if (request.getAvatarUrl() != null) {
            String avatarUrl = request.getAvatarUrl().trim();
            if (!isValidHttpUrl(avatarUrl)) {
                throw new BusinessException(UserErrorCodeEnum.AVATAR_URL_INVALID);
            }
            if (!Objects.equals(avatarUrl, currentUser.getAvatarUrl())) {
                update.setAvatarUrl(avatarUrl);
                changed = true;
            }
        }

        if (!changed) {
            return true;
        }
        try {
            if (!updateById(update)) {
                throw new BusinessException(UserErrorCodeEnum.PROFILE_UPDATE_FAILED);
            }
        } catch (DuplicateKeyException exception) {
            // 并发修改时仍由数据库唯一索引保证账号唯一。
            throw new BusinessException(UserErrorCodeEnum.ACCOUNT_ALREADY_EXISTS);
        }
        return true;
    }

    @Transactional(rollbackFor = Exception.class)
    @Override
    public boolean changePassword(long userId, ChangePasswordRequestDTO request) {
        if (request == null
                || !StringUtils.hasText(request.getOldPassword())
                || !StringUtils.hasText(request.getNewPassword())
                || !StringUtils.hasText(request.getConfirm())) {
            throw new BusinessException(
                    CommonErrorCodeEnum.PARAM_ERROR,
                    "当前密码、新密码和确认密码不能为空"
            );
        }

        UserAccountDO user = lockActiveUser(userId);
        checkCurrentPassword(user, request.getOldPassword());
        validateNewPassword(request.getNewPassword(), request.getConfirm());

        UserAccountDO update = new UserAccountDO();
        update.setId(userId);
        update.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        if (!updateById(update)) {
            throw new BusinessException(UserErrorCodeEnum.PASSWORD_CHANGE_FAILED);
        }
        return true;
    }

    @Transactional(rollbackFor = Exception.class)
    @Override
    public boolean bindPhone(long userId, String phone) {
        UserAccountDO user = getActiveUser(userId);
        String normalizedPhone = phone == null ? null : phone.trim();
        if (!StringUtils.hasText(normalizedPhone)
                || !PHONE_PATTERN.matcher(normalizedPhone).matches()) {
            throw new BusinessException(UserErrorCodeEnum.PHONE_FORMAT_INVALID);
        }
        if (!normalizedPhone.equals(user.getPhone())
                && contactExists(UserAccountDO::getPhone, normalizedPhone, userId)) {
            throw new BusinessException(UserErrorCodeEnum.PHONE_ALREADY_BOUND);
        }

        UserAccountDO update = new UserAccountDO();
        update.setId(userId);
        update.setPhone(normalizedPhone);
        try {
            if (!updateById(update)) {
                throw new BusinessException(UserErrorCodeEnum.CONTACT_UPDATE_FAILED);
            }
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(UserErrorCodeEnum.PHONE_ALREADY_BOUND);
        }
        return true;
    }

    @Transactional(rollbackFor = Exception.class)
    @Override
    public boolean unbindPhone(long userId) {
        getActiveUser(userId);
        LambdaUpdateWrapper<UserAccountDO> update = new LambdaUpdateWrapper<>();
        update.eq(UserAccountDO::getId, userId).set(UserAccountDO::getPhone, null);
        if (!update(update)) {
            throw new BusinessException(UserErrorCodeEnum.CONTACT_UPDATE_FAILED);
        }
        return true;
    }

    @Override
    public Issue issueBindingCode(long userId, String address, String password, String clientIp) {
        String email = RegistrationEmailAddress.normalize(address);
        UserAccountDO user = getActiveUser(userId);
        checkBinding(user, email, password);
        return emailVerification.issueBinding(email, clientIp, userId, emailCredentialState(user));
    }

    @Transactional(rollbackFor = Exception.class)
    @Override
    public void bindEmail(long userId, BindEmailRequestDTO request) {
        String email = RegistrationEmailAddress.normalize(request.email());
        UserAccountDO user = lockActiveUser(userId);
        checkBinding(user, email, request.password());
        emailVerification.consumeBinding(email, request.issueId(), request.code(), userId, emailCredentialState(user));

        String previousEmail = user.getEmail();
        boolean replacing = StringUtils.hasText(previousEmail);
        if (replacing && !baseMapper.claimEmail(userId, previousEmail)) {
            throw new BusinessException(UserErrorCodeEnum.EMAIL_ALREADY_BOUND);
        }
        if (!baseMapper.claimEmail(userId, email)) {
            throw new BusinessException(UserErrorCodeEnum.EMAIL_ALREADY_BOUND);
        }
        try {
            if (!lambdaUpdate().eq(UserAccountDO::getId, userId)
                    .set(UserAccountDO::getEmail, email)
                    .set(UserAccountDO::getEmailBindingVersion, Math.incrementExact(user.getEmailBindingVersion()))
                    .update()) {
                throw new BusinessException(UserErrorCodeEnum.CONTACT_UPDATE_FAILED);
            }
        } catch (DuplicateKeyException e) {
            throw new BusinessException(UserErrorCodeEnum.EMAIL_ALREADY_BOUND);
        }
        if (replacing) {
            events.publishEvent(new EmailChangedEvent(previousEmail));
        }
    }

    private void checkBinding(UserAccountDO user, String email, String password) {
        checkCurrentPassword(user, password);
        if (StringUtils.hasText(user.getEmail()) && RegistrationEmailAddress.mailboxKey(user.getEmail())
                .equals(RegistrationEmailAddress.mailboxKey(email))) {
            throw new BusinessException(UserErrorCodeEnum.EMAIL_BINDING_UNCHANGED);
        }
        if (contactExists(UserAccountDO::getEmail, email, user.getId())) {
            throw new BusinessException(UserErrorCodeEnum.EMAIL_ALREADY_BOUND);
        }
    }

    @Transactional(rollbackFor = Exception.class)
    @Override
    public Issue issuePasswordResetCode(String address, String clientIp) {
        String email = RegistrationEmailAddress.normalize(address);
        UserAccountDO user = lockRecoveryAccount(email);
        if (user == null) {
            return emailVerification.issueReset(email, clientIp, null, null);
        }
        return emailVerification.issueReset(email, clientIp, user.getId(), emailCredentialState(user));
    }

    @Transactional(rollbackFor = Exception.class)
    @Override
    public void resetPassword(ResetPasswordRequestDTO request) {
        String email = RegistrationEmailAddress.normalize(request.email());
        validateNewPassword(request.newPassword(), request.confirm());
        UserAccountDO user = lockRecoveryAccount(email);
        if (user == null) {
            throw new BusinessException(MailErrorCode.INVALID_CODE);
        }
        emailVerification.consumeReset(email, request.issueId(), request.code(), user.getId(), emailCredentialState(user));
        if (!lambdaUpdate().eq(UserAccountDO::getId, user.getId())
                .set(UserAccountDO::getPasswordHash, passwordEncoder.encode(request.newPassword())).update()) {
            throw new BusinessException(UserErrorCodeEnum.PASSWORD_CHANGE_FAILED);
        }
        events.publishEvent(new PasswordResetEvent(user.getId(), email));
    }

    private UserAccountDO lockRecoveryAccount(String email) {
        LambdaQueryWrapper<UserAccountDO> query = new LambdaQueryWrapper<UserAccountDO>()
                .eq(UserAccountDO::getEmail, email)
                .eq(UserAccountDO::getStatus, NORMAL_STATUS)
                .last("FOR UPDATE");
        UserAccountDO user = getOne(query);
        // utf8mb4_0900_ai_ci 可能返回忽略重音后相同的地址，不能将找回邮件寄给它。
        return matchesEmail(user, email) ? user : null;
    }

    private boolean matchesEmail(UserAccountDO user, String normalizedEmail) {
        return user != null && user.getEmail() != null
                && normalizedEmail.equals(user.getEmail().trim().toLowerCase(Locale.ROOT));
    }

    private String emailCredentialState(UserAccountDO user) {
        // 版本号随绑定事务递增，换回原地址也不会重新激活此前签发的验证码。
        return user.getPasswordHash() + "|" + user.getEmailBindingVersion() + "|" + Objects.toString(user.getEmail(), "");
    }

    private UserAccountDO lockActiveUser(long id) {
        UserAccountDO user = getOne(new LambdaQueryWrapper<UserAccountDO>().eq(UserAccountDO::getId, id).last("FOR UPDATE"));
        if (user == null) {
            throw new BusinessException(UserErrorCodeEnum.NOT_LOGGED_IN);
        }
        validateAccountStatus(user);
        return user;
    }

    private void checkCurrentPassword(UserAccountDO user, String password) {
        if (!StringUtils.hasText(password) || password.getBytes(StandardCharsets.UTF_8).length > MAX_BCRYPT_PASSWORD_BYTES
                || !StringUtils.hasText(user.getPasswordHash()) || !passwordEncoder.matches(password, user.getPasswordHash())) {
            throw new BusinessException(UserErrorCodeEnum.CURRENT_PASSWORD_INVALID);
        }
    }

    @Override
    public PageResult<AdminUserVO> listAdminUsers(
            long operatorUserId, AdminUserQueryDTO query) {
        requireAdmin(operatorUserId, false);
        AdminUserQueryDTO safeQuery = query == null ? new AdminUserQueryDTO() : query;
        long current = safeQuery.getCurrent() == null || safeQuery.getCurrent() < 1L
                ? DEFAULT_PAGE : safeQuery.getCurrent();
        long pageSize = safeQuery.getPageSize() == null || safeQuery.getPageSize() < 1L
                ? DEFAULT_PAGE_SIZE : safeQuery.getPageSize();
        if (pageSize > MAX_PAGE_SIZE) {
            throw new BusinessException(
                    CommonErrorCodeEnum.PARAM_ERROR,
                    "pageSize 不能超过 20"
            );
        }

        String account = StringUtils.hasText(safeQuery.getUserid())
                ? safeQuery.getUserid().trim() : null;
        String nickname = StringUtils.hasText(safeQuery.getNickname())
                ? safeQuery.getNickname().trim() : null;
        UserRoleEnum role = null;
        if (StringUtils.hasText(safeQuery.getRole())) {
            role = UserRoleEnum.fromAccess(safeQuery.getRole().trim())
                    .orElseThrow(() ->
                            new BusinessException(UserErrorCodeEnum.ADMIN_ROLE_INVALID));
        }
        if (safeQuery.getStatus() != null
                && !VALID_STATUSES.contains(safeQuery.getStatus())) {
            throw new BusinessException(
                    CommonErrorCodeEnum.PARAM_ERROR,
                    "账号状态取值不正确"
            );
        }

        Page<UserAccountDO> page = new Page<>(current, pageSize);
        LambdaQueryWrapper<UserAccountDO> wrapper = new LambdaQueryWrapper<>();
        wrapper.select(
                        UserAccountDO::getUserAccount,
                        UserAccountDO::getNickname,
                        UserAccountDO::getAvatarUrl,
                        UserAccountDO::getGender,
                        UserAccountDO::getRole,
                        UserAccountDO::getStatus,
                        UserAccountDO::getCreatedAt,
                        UserAccountDO::getLastLoginAt)
                .eq(account != null, UserAccountDO::getUserAccount, account)
                .like(nickname != null, UserAccountDO::getNickname, nickname)
                .eq(role != null, UserAccountDO::getRole,
                        role == null ? null : role.getCode())
                .eq(safeQuery.getStatus() != null,
                        UserAccountDO::getStatus, safeQuery.getStatus())
                .orderByDesc(UserAccountDO::getId);

        Page<UserAccountDO> result = page(page, wrapper);
        List<AdminUserVO> users = result.getRecords().stream()
                .map(this::toAdminUserVO)
                .collect(Collectors.toList());
        return new PageResult<>(users, result.getTotal());
    }

    @Transactional(rollbackFor = Exception.class)
    @Override
    public boolean changeUserRole(
            long operatorUserId, String targetAccount, String roleAccess) {
        requireAdmin(operatorUserId, true);
        if (!StringUtils.hasText(targetAccount)) {
            throw new BusinessException(UserErrorCodeEnum.ADMIN_TARGET_NOT_FOUND);
        }

        UserRoleEnum nextRole = UserRoleEnum.fromAccess(
                        roleAccess == null ? null : roleAccess.trim())
                .filter(role -> role == UserRoleEnum.USER || role == UserRoleEnum.ADMIN)
                .orElseThrow(() ->
                        new BusinessException(UserErrorCodeEnum.ADMIN_ROLE_INVALID));

        LambdaQueryWrapper<UserAccountDO> targetQuery = new LambdaQueryWrapper<>();
        targetQuery.eq(UserAccountDO::getUserAccount, targetAccount.trim());
        UserAccountDO target = getOne(targetQuery);
        if (target == null) {
            throw new BusinessException(UserErrorCodeEnum.ADMIN_TARGET_NOT_FOUND);
        }
        if (target.getId().equals(operatorUserId)) {
            throw new BusinessException(UserErrorCodeEnum.ADMIN_SELF_ROLE_CHANGE_FORBIDDEN);
        }
        if (Integer.valueOf(UserRoleEnum.SUPER_ADMIN.getCode()).equals(target.getRole())) {
            throw new BusinessException(UserErrorCodeEnum.ADMIN_SUPER_ROLE_IMMUTABLE);
        }
        if (!Integer.valueOf(NORMAL_STATUS).equals(target.getStatus())) {
            throw new BusinessException(UserErrorCodeEnum.ADMIN_TARGET_UNAVAILABLE);
        }
        if (Integer.valueOf(nextRole.getCode()).equals(target.getRole())) {
            throw new BusinessException(UserErrorCodeEnum.ADMIN_ROLE_UNCHANGED);
        }

        UserAccountDO update = new UserAccountDO();
        update.setId(target.getId());
        update.setRole(nextRole.getCode());
        if (!updateById(update)) {
            throw new BusinessException(UserErrorCodeEnum.ADMIN_ROLE_UPDATE_FAILED);
        }
        return true;
    }

    private UserAccountDO getActiveUser(long userId) {
        UserAccountDO user = getById(userId);
        if (user == null) {
            throw new BusinessException(UserErrorCodeEnum.NOT_LOGGED_IN);
        }
        validateAccountStatus(user);
        return user;
    }

    private UserRoleEnum requireAdmin(long userId, boolean superAdminRequired) {
        UserAccountDO operator = getActiveUser(userId);
        UserRoleEnum role = UserRoleEnum.fromCode(operator.getRole())
                .orElseThrow(() ->
                        new BusinessException(UserErrorCodeEnum.ACCESS_DENIED));
        if (superAdminRequired && role != UserRoleEnum.SUPER_ADMIN) {
            throw new BusinessException(UserErrorCodeEnum.ACCESS_DENIED);
        }
        if (!superAdminRequired
                && role != UserRoleEnum.ADMIN
                && role != UserRoleEnum.SUPER_ADMIN) {
            throw new BusinessException(UserErrorCodeEnum.ACCESS_DENIED);
        }
        return role;
    }

    private <T> boolean contactExists(
            com.baomidou.mybatisplus.core.toolkit.support.SFunction<UserAccountDO, T> column,
            T value,
            long currentUserId) {
        LambdaQueryWrapper<UserAccountDO> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(column, value).ne(UserAccountDO::getId, currentUserId);
        return count(wrapper) > 0;
    }

    private void validateNewPassword(String password, String confirmation) {
        if (!StringUtils.hasText(password) || !StringUtils.hasText(confirmation)) {
            throw new BusinessException(CommonErrorCodeEnum.PARAM_ERROR, "请填写新密码和确认密码");
        }
        if (password.length() < MIN_PASSWORD_LENGTH) {
            throw new BusinessException(UserErrorCodeEnum.PASSWORD_TOO_SHORT);
        }
        if (password.getBytes(StandardCharsets.UTF_8).length
                > MAX_BCRYPT_PASSWORD_BYTES) {
            throw new BusinessException(UserErrorCodeEnum.PASSWORD_TOO_LONG);
        }
        if (!password.equals(confirmation)) {
            throw new BusinessException(UserErrorCodeEnum.PASSWORD_MISMATCH);
        }
    }

    private boolean isValidHttpUrl(String value) {
        if (!StringUtils.hasText(value) || value.length() > MAX_AVATAR_URL_LENGTH) {
            return false;
        }
        try {
            URI uri = new URI(value);
            String scheme = uri.getScheme();
            return ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))
                    && StringUtils.hasText(uri.getHost());
        } catch (URISyntaxException exception) {
            return false;
        }
    }

    private AdminUserVO toAdminUserVO(UserAccountDO user) {
        String role = UserRoleEnum.fromCode(user.getRole())
                .map(UserRoleEnum::getAccess)
                .orElseThrow(() ->
                        new BusinessException(UserErrorCodeEnum.ACCOUNT_UNAVAILABLE));
        return new AdminUserVO(
                user.getUserAccount(),
                user.getNickname(),
                user.getAvatarUrl(),
                user.getGender(),
                role,
                user.getStatus(),
                formatTime(user.getCreatedAt()),
                formatTime(user.getLastLoginAt())
        );
    }

    private String formatTime(LocalDateTime value) {
        return value == null ? null : RESPONSE_TIME_FORMATTER.format(value);
    }

    private void validateAccountStatus(UserAccountDO user) {
        Integer status = user.getStatus();
        if (Integer.valueOf(DISABLED_STATUS).equals(status)) {
            BanNoticeVO banNotice = userBanService.resolveActiveBan(user.getId());
            if (banNotice != null) {
                throw new AccountBannedException(banNotice);
            }
            // resolveActiveBan 可能刚刚完成临时封禁的懒过期处理。
            UserAccountDO refreshed = getById(user.getId());
            if (refreshed != null
                    && Integer.valueOf(NORMAL_STATUS).equals(refreshed.getStatus())) {
                user.setStatus(NORMAL_STATUS);
                return;
            }
            throw new BusinessException(UserErrorCodeEnum.ACCOUNT_DISABLED);
        }
        if (Integer.valueOf(CANCELLED_STATUS).equals(status)) {
            throw new BusinessException(UserErrorCodeEnum.ACCOUNT_CANCELLED);
        }
        if (!Integer.valueOf(NORMAL_STATUS).equals(status)) {
            throw new BusinessException(UserErrorCodeEnum.ACCOUNT_UNAVAILABLE);
        }
    }

    /**
     * 数据库角色是后端授权依据。空值或未知角色一律拒绝，避免错误数据被降级放行。
     */
    private String validateAndGetAccess(UserAccountDO user) {
        return UserRoleEnum.fromCode(user.getRole())
                .map(UserRoleEnum::getAccess)
                .orElseThrow(() -> new BusinessException(UserErrorCodeEnum.ACCOUNT_UNAVAILABLE));
    }

    private boolean isLoginAccountFormatValid(String account) {
        return CUSTOM_ACCOUNT_PATTERN.matcher(account).matches()
                || DEFAULT_ACCOUNT_PATTERN.matcher(account).matches();
    }

    private String createTemporaryAccount() {
        return TEMPORARY_ACCOUNT_PREFIX
                + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
    }

    /**
     * 生成默认头像地址，昵称作为渲染种子并做 URL 编码，
     * 避免中文等字符破坏查询参数格式。
     */
    private String buildAvatarUrl(String seed) {
        try {
            return "https://api.dicebear.com/9.x/notionists/svg?seed="
                    + URLEncoder.encode(seed, "UTF-8");
        } catch (UnsupportedEncodingException exception) {
            // UTF-8 是 Java 平台必须支持的编码，此处仅作防御。
            return "https://api.dicebear.com/9.x/notionists/svg?seed=" + seed;
        }
    }

}
