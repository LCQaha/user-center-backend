package com.lcq.usercenterbackend.user.service;

import com.lcq.usercenterbackend.common.PageResult;
import com.lcq.usercenterbackend.common.error.CommonErrorCodeEnum;
import com.lcq.usercenterbackend.user.dto.CurrentUserDTO;
import com.lcq.usercenterbackend.user.dto.LoginResultDTO;
import com.lcq.usercenterbackend.user.dto.RegisterResultDTO;
import com.lcq.usercenterbackend.user.dto.UserSearchRequestDTO;
import com.lcq.usercenterbackend.user.model.do_.UserAccountDO;
import com.baomidou.mybatisplus.spring.service.IService;
import com.lcq.usercenterbackend.user.error.UserErrorCodeEnum;
import com.lcq.usercenterbackend.user.vo.PublicUserVO;

/**
* @author Lenovo
* @description 针对表【user_account(用户账户表)】的数据库操作Service
* @createDate 2026-08-28 16:12:02
*/
public interface UserAccountService extends IService<UserAccountDO> {

    /**
     * 使用密码注册新用户，并可指定自定义账号。
     *
     * <p>自定义账号会去除首尾空白，且必须以字母开头，只包含字母、数字或下划线，
     * 长度为 4～20 个字符；账号为空时使用“用户 ID + 100000”作为默认账号。
     * 密码不会去除空白，长度不得少于 8 个字符，且其 UTF-8 编码不得超过
     * 72 字节；确认密码必须与密码完全一致。</p>
     *
     * <p>注册成功后创建一个状态正常的用户，并以不可逆哈希保存密码。
     * 参数不合法、账号重复或保存失败时不创建用户。</p>
     *
     * @param userAccount 可选的自定义登录账号，为空时自动生成默认账号
     * @param password 原始登录密码，不能为 {@code null}、空字符串或纯空白字符串
     * @param confirmPassword 确认密码，不能为 {@code null}、空字符串或纯空白字符串
     * @return 注册成功后的用户 ID 与最终登录账号
     * @throws com.lcq.usercenterbackend.common.exception.BusinessException
     *         参数不合法、账号重复或保存失败时抛出，错误码见 {@link UserErrorCodeEnum}
     */
    RegisterResultDTO register(String userAccount, String password, String confirmPassword);

    /**
     * 使用账号和原始密码验证用户身份。
     *
     * <p>当前仅支持账号加密码登录。账号会去除首尾空白，密码保持原样参与校验。
     * 为避免泄露账号是否存在，账号格式错误、账号不存在和密码错误统一返回
     * {@link UserErrorCodeEnum#ACCOUNT_OR_PASSWORD_INVALID}。</p>
     *
     * <p>验证通过后还会检查账号状态并更新最后登录时间；只有全部操作成功时
     * 才返回建立 Session 所需的登录结果。账号存在重复数据时返回
     * {@link UserErrorCodeEnum#ACCOUNT_UNAVAILABLE}。</p>
     *
     * @param userAccount 登录账号，不能为 {@code null}、空字符串或纯空白字符串
     * @param password    原始登录密码，不能为 {@code null}、空字符串或纯空白字符串
     * @return 建立登录态所需的用户 ID 与权限标识
     * @throws com.lcq.usercenterbackend.common.exception.BusinessException 登录失败时抛出，错误码见 {@link UserErrorCodeEnum}
     */
    LoginResultDTO login(String userAccount, String password);

    /**
     * 根据 Session 中的用户 ID 查询当前用户资料。
     *
     * @param userId Session 中保存的用户 ID
     * @return 当前用户资料
     * @throws com.lcq.usercenterbackend.common.exception.BusinessException
     *         用户不存在或账号状态不可用时抛出
     */
    CurrentUserDTO getCurrentUser(long userId);

    /**
     * 记录一次成功登录的时间。
     *
     * @param userId 用户 ID
     * @return 是否更新成功
     */
    boolean updateLastLoginTime(long userId);

    boolean deleteUser(long userId);

    /**
     * 分页搜索其他用户，只返回公开信息（登录账号、昵称、头像）。
     *
     * <p>userid（登录账号，对应 user_account 表的 user_account 字段）为空表示
     * 不按账号过滤，nickname 为空白表示不按昵称过滤；分页参数缺省为第 1 页、
     * 每页 10 条，pageSize 上限 20。已注销用户由逻辑删除自动过滤。</p>
     *
     * @param request 查询条件与分页参数，不能为 {@code null}
     * @return 公开用户信息分页结果
     * @throws com.lcq.usercenterbackend.common.exception.BusinessException
     *         分页参数不合法时抛出，错误码见 {@link CommonErrorCodeEnum#PARAM_ERROR}
     */
    PageResult<PublicUserVO> searchUsers(UserSearchRequestDTO request);
}
