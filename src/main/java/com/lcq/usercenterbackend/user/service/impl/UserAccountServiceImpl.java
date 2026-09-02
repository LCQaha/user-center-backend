package com.lcq.usercenterbackend.user.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.lcq.usercenterbackend.common.PageResult;
import com.lcq.usercenterbackend.common.error.CommonErrorCodeEnum;
import com.lcq.usercenterbackend.common.exception.BusinessException;
import com.lcq.usercenterbackend.user.dto.CurrentUserDTO;
import com.lcq.usercenterbackend.user.dto.LoginResultDTO;
import com.lcq.usercenterbackend.user.dto.UserSearchRequestDTO;
import com.lcq.usercenterbackend.user.error.UserErrorCodeEnum;
import com.lcq.usercenterbackend.user.model.do_.UserAccountDO;
import com.lcq.usercenterbackend.user.mapper.UserAccountMapper;
import com.lcq.usercenterbackend.user.service.UserAccountService;
import com.lcq.usercenterbackend.user.vo.PublicUserVO;
import lombok.extern.slf4j.Slf4j;
import org.apache.ibatis.exceptions.TooManyResultsException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 针对表【user_account（用户账户表）】的数据库操作 Service 实现。
 */
@Slf4j
@Service
public class UserAccountServiceImpl extends ServiceImpl<UserAccountMapper, UserAccountDO>
        implements UserAccountService {

    /** 账号以字母开头，只允许字母、数字、下划线，长度为 4～20。 */
    private static final Pattern ACCOUNT_PATTERN =
            Pattern.compile("^[a-zA-Z][a-zA-Z0-9_]{3,19}$");

    private static final int MIN_PASSWORD_LENGTH = 8;
    // BCrypt只能处理前72字节
    private static final int MAX_BCRYPT_PASSWORD_BYTES = 72;
    private static final int DEFAULT_GENDER = 0;
    private static final int NORMAL_STATUS = 0;
    private static final int DISABLED_STATUS = 1;
    private static final int CANCELLED_STATUS = 2;
    private static final String DEFAULT_ACCESS = "user";

    private final PasswordEncoder passwordEncoder;

    private static final long DEFAULT_PAGE = 1L;
    private static final long DEFAULT_PAGE_SIZE = 10L;
    private static final long MAX_PAGE_SIZE = 20L;

    public UserAccountServiceImpl(PasswordEncoder passwordEncoder) {
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(rollbackFor = Exception.class)
    @Override
    public long register(String userAccount, String password, String confirmPassword) {
        // 基础参数校验：避免后续账号处理和密码编码出现无意义操作。
        if (!StringUtils.hasText(userAccount)
                || !StringUtils.hasText(password)
                || !StringUtils.hasText(confirmPassword)) {
            throw new BusinessException(
                    CommonErrorCodeEnum.PARAM_ERROR,
                    "注册参数不能为空"
            );
        }

        // 账号规范化与格式校验：只去除账号首尾空白，密码保持用户原始输入。
        String account = userAccount.trim();
        if (!ACCOUNT_PATTERN.matcher(account).matches()) {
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
        LambdaQueryWrapper<UserAccountDO> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(UserAccountDO::getUserAccount, account);
        if (count(queryWrapper) > 0) {
            throw new BusinessException(UserErrorCodeEnum.ACCOUNT_ALREADY_EXISTS);
        }

        // 初始化新用户的默认资料，密码只保存编码后的哈希值。
        UserAccountDO user = new UserAccountDO();
        user.setUserAccount(account);
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setNickname(account);
        user.setGender(DEFAULT_GENDER);
        user.setStatus(NORMAL_STATUS);
        user.setAvatarUrl("https://api.dicebear.com/9.x/notionists/svg?seed=" + user.getNickname());

        try {
            boolean saved = save(user);
            if (!saved || user.getId() == null) {
                log.error("注册失败：用户保存失败，账号：{}", account);
                throw new BusinessException(UserErrorCodeEnum.USER_SAVE_FAILED);
            }
        } catch (DuplicateKeyException exception) {
            // count 后仍可能发生并发注册，数据库唯一索引是最终防线。
            log.warn("注册失败：账号已存在，账号：{}", account);
            throw new BusinessException(UserErrorCodeEnum.ACCOUNT_ALREADY_EXISTS);
        }

        log.info("注册成功，用户 ID：{}，账号：{}", user.getId(), account);
        return user.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    @Override
    public LoginResultDTO login(String userAccount, String password) {
        // 基础参数校验：登录仅接受账号和密码，任一缺失都不进入数据库查询。
        if (!StringUtils.hasText(userAccount) || !StringUtils.hasText(password)) {
            throw new BusinessException(
                    CommonErrorCodeEnum.PARAM_ERROR,
                    "账号和密码不能为空"
            );
        }

        // 非法账号格式和超长密码统一按凭证错误处理，避免泄露额外校验信息。
        String account = userAccount.trim();
        int passwordBytes = password.getBytes(StandardCharsets.UTF_8).length;
        if (!ACCOUNT_PATTERN.matcher(account).matches()
                || passwordBytes > MAX_BCRYPT_PASSWORD_BYTES) {
            throw new BusinessException(UserErrorCodeEnum.ACCOUNT_OR_PASSWORD_INVALID);
        }

        // 账号应由唯一索引保证唯一；若存在历史重复数据，则拒绝登录并记录异常。
        LambdaQueryWrapper<UserAccountDO> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(UserAccountDO::getUserAccount, account);
        UserAccountDO user;
        try {
            user = getOne(queryWrapper);
        } catch (TooManyResultsException exception) {
            log.error("登录失败：账号存在重复数据，账号：{}", account, exception);
            throw new BusinessException(UserErrorCodeEnum.ACCOUNT_UNAVAILABLE);
        }

        // 先校验密码再检查账号状态，防止通过状态提示探测某个账号是否存在。
        if (user == null
                || !StringUtils.hasText(user.getPasswordHash())
                || !passwordEncoder.matches(password, user.getPasswordHash())) {
            throw new BusinessException(UserErrorCodeEnum.ACCOUNT_OR_PASSWORD_INVALID);
        }

        // 凭证通过后再判断账号是否具备登录资格。
        validateAccountStatus(user);

        // 最后登录时间写入成功后，才认为本次登录完整成功。
        if (!updateLastLoginTime(user.getId())) {
            log.error("登录失败：最后登录时间更新失败，用户 ID：{}", user.getId());
            throw new BusinessException(UserErrorCodeEnum.LOGIN_TIME_UPDATE_FAILED);
        }

        log.info("登录成功，用户 ID：{}，账号：{}", user.getId(), account);
        return new LoginResultDTO(user.getId(), DEFAULT_ACCESS);
    }

    @Override
    public CurrentUserDTO getCurrentUser(long userId) {
        UserAccountDO user = getById(userId);
        if (user == null) {
            throw new BusinessException(UserErrorCodeEnum.NOT_LOGGED_IN);
        }

        validateAccountStatus(user);
        return new CurrentUserDTO(
                user.getId(),
                user.getNickname(),
                user.getAvatarUrl(),
                DEFAULT_ACCESS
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
    public boolean deleteUser(long userId) {
        // 存在性校验：getById 会自动带 @TableLogic 的 deleted_at IS NULL 过滤
        UserAccountDO user = getById(userId);
        if (user == null) {
            throw new BusinessException(UserErrorCodeEnum.NOT_LOGGED_IN);
        }

        // @TableLogic 生效，实际执行：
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

        Page<UserAccountDO> page = new Page<>(current, pageSize);
        LambdaQueryWrapper<UserAccountDO> queryWrapper = new LambdaQueryWrapper<>();
        // 安全红线：只查公开三列，passwordHash/phone/email 永不出库。
        queryWrapper
                .select(UserAccountDO::getUserAccount,
                        UserAccountDO::getNickname,
                        UserAccountDO::getAvatarUrl)
                .eq(account != null, UserAccountDO::getUserAccount, account)
                .like(account != null,
                        UserAccountDO::getNickname, request.getNickname().trim())
                .orderByDesc(UserAccountDO::getId);

        // @TableLogic 的 deleted_at IS NULL 会自动带上，已注销用户不会出现。
        Page<UserAccountDO> result = page(page, queryWrapper);

        List<PublicUserVO> voList = result.getRecords().stream()
                .map(user -> new PublicUserVO(
                        user.getUserAccount(), user.getNickname(), user.getAvatarUrl()))
                .collect(Collectors.toList());
        return new PageResult<>(voList, result.getTotal());
    }

    private void validateAccountStatus(UserAccountDO user) {
        Integer status = user.getStatus();
        if (Integer.valueOf(DISABLED_STATUS).equals(status)) {
            throw new BusinessException(UserErrorCodeEnum.ACCOUNT_DISABLED);
        }
        if (Integer.valueOf(CANCELLED_STATUS).equals(status)) {
            throw new BusinessException(UserErrorCodeEnum.ACCOUNT_CANCELLED);
        }
        if (!Integer.valueOf(NORMAL_STATUS).equals(status)) {
            throw new BusinessException(UserErrorCodeEnum.ACCOUNT_UNAVAILABLE);
        }
    }

}
