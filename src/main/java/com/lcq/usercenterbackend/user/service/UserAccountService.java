package com.lcq.usercenterbackend.user.service;

import com.lcq.usercenterbackend.common.PageResult;
import com.lcq.usercenterbackend.mail.RegistrationEmailVerificationService.Issue;
import com.lcq.usercenterbackend.user.dto.BindEmailRequestDTO;
import com.lcq.usercenterbackend.user.dto.ResetPasswordRequestDTO;
import com.lcq.usercenterbackend.common.error.CommonErrorCodeEnum;
import com.lcq.usercenterbackend.user.dto.CurrentUserDTO;
import com.lcq.usercenterbackend.user.dto.AccountProfileUpdateRequestDTO;
import com.lcq.usercenterbackend.user.dto.AdminUserQueryDTO;
import com.lcq.usercenterbackend.user.dto.ChangePasswordRequestDTO;
import com.lcq.usercenterbackend.user.dto.LoginResultDTO;
import com.lcq.usercenterbackend.user.dto.RegisterResultDTO;
import com.lcq.usercenterbackend.user.dto.UserRegisterRequestDTO;
import com.lcq.usercenterbackend.user.dto.UserSearchRequestDTO;
import com.lcq.usercenterbackend.user.model.do_.UserAccountDO;
import com.baomidou.mybatisplus.spring.service.IService;
import com.lcq.usercenterbackend.user.error.UserErrorCodeEnum;
import com.lcq.usercenterbackend.user.vo.PublicUserVO;
import com.lcq.usercenterbackend.user.vo.AccountProfileVO;
import com.lcq.usercenterbackend.user.vo.AdminUserVO;

/**
* @author Lenovo
* @description 针对表【user_account(用户账户表)】的数据库操作Service
* @createDate 2026-08-28 16:12:02
*/
public interface UserAccountService extends IService<UserAccountDO> {

    /**
     * 使用已验证且尚未被占用的邮箱和密码注册新用户。
     *
     * <p>昵称会去除首尾空白，长度不得少于 1 个、超过 30 个字符。自定义账号
     * 会去除首尾空白，且必须以字母开头，只包含字母、数字或下划线，长度为
     * 4～20 个字符；账号为空时使用“用户 ID + 100000”作为默认账号。
     * 密码不会去除空白，长度不得少于 8 个字符，且其 UTF-8 编码不得超过
     * 72 字节；确认密码必须与密码完全一致。</p>
     *
     * <p>注册成功后创建一个状态正常的用户，昵称与头像种子取自去除空白后的
     * 昵称，并以不可逆哈希保存密码。参数不合法、账号重复或保存失败时不创建用户。</p>
     *
     * @param request 注册资料、邮箱以及本次邮件验证码和签发 ID
     * @return 注册成功后的用户 ID 与最终登录账号
     * @throws com.lcq.usercenterbackend.common.exception.BusinessException
     *         参数不合法、账号重复或保存失败时抛出，错误码见 {@link UserErrorCodeEnum}
     */
    RegisterResultDTO register(UserRegisterRequestDTO request);

    /**
     * 使用账号或当前绑定邮箱，以及原始密码验证用户身份。
     *
     * <p>登录标识去除首尾空白，邮箱统一为小写。密码保持原样参与校验。
     * 登录标识格式错误、找不到用户和密码错误统一返回
     * {@link UserErrorCodeEnum#ACCOUNT_OR_PASSWORD_INVALID}。</p>
     *
     * <p>验证通过后还会检查账号状态并更新最后登录时间；只有全部操作成功时
     * 才返回建立 Session 所需的登录结果。账号存在重复数据时返回
     * {@link UserErrorCodeEnum#ACCOUNT_UNAVAILABLE}。</p>
     *
     * @param identifier 登录账号或当前绑定邮箱
     * @param password    原始登录密码，不能为 {@code null}、空字符串或纯空白字符串
     * @return 建立登录态所需的用户 ID 与权限标识
     * @throws com.lcq.usercenterbackend.common.exception.BusinessException 登录失败时抛出，错误码见 {@link UserErrorCodeEnum}
     */
    LoginResultDTO login(String identifier, String password);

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

    /**
     * 永久注销当前账号。
     *
     * <p>注销是不可逆操作，必须通过双重确认：{@code confirmation} 必须等于固定确认词
     * {@code DELETE}，且 {@code rawPassword} 必须与数据库中当前密码哈希匹配。
     * 任一确认不通过都会抛出业务异常且不删除账号；全部通过后执行逻辑删除。</p>
     *
     * @param userId       当前登录用户 ID（必须来自 Session，不能来自请求参数）
     * @param rawPassword  当前账号的原始密码，用于确认账号所有权
     * @param confirmation 永久注销确认词，必须等于 DELETE
     * @return 注销是否成功
     * @throws com.lcq.usercenterbackend.common.exception.BusinessException
     *         确认词错误或密码为空时错误码为 {@link UserErrorCodeEnum#DELETE_CONFIRMATION_INVALID}，
     *         当前密码不匹配时为 {@link UserErrorCodeEnum#DELETE_PASSWORD_INVALID}，
     *         用户不存在时为 {@link UserErrorCodeEnum#NOT_LOGGED_IN}，
     *         删除执行失败时为 {@link UserErrorCodeEnum#USER_DELETE_FAILED}
     */
    boolean deleteUser(long userId, String rawPassword, String confirmation);

    /**
     * 分页搜索其他用户，只返回公开信息（登录账号、昵称、头像）。
     *
     * <p>userid（登录账号，对应 user_account 表的 user_account 字段）为空表示
     * 不按账号过滤，nickname 为空白表示不按昵称过滤；当两者均为空（未提供任何
     * 过滤条件）时直接返回空结果、不执行查询，避免空搜索返回全量用户。
     * 分页参数缺省为第 1 页、每页 10 条，pageSize 上限 20。已注销用户由逻辑删除
     * 自动过滤。</p>
     *
     * @param request 查询条件与分页参数，不能为 {@code null}
     * @return 公开用户信息分页结果
     * @throws com.lcq.usercenterbackend.common.exception.BusinessException
     *         分页参数不合法时抛出，错误码见 {@link CommonErrorCodeEnum#PARAM_ERROR}
     */
    PageResult<PublicUserVO> searchUsers(UserSearchRequestDTO request);

    /** 获取当前用户的账户设置资料。 */
    AccountProfileVO getAccountProfile(long userId);

    /** 更新当前用户的登录账号、昵称、性别或头像。 */
    boolean updateProfile(long userId, AccountProfileUpdateRequestDTO request);

    /** 校验当前密码后修改密码哈希。 */
    boolean changePassword(long userId, ChangePasswordRequestDTO request);

    /** 直接绑定或更换手机号，不执行短信验证码流程。 */
    boolean bindPhone(long userId, String phone);

    /** 解绑当前用户的手机号。 */
    boolean unbindPhone(long userId);

    Issue issueBindingCode(long userId, String email, String password, String clientIp);

    /** 验证当前密码和目标邮箱后，首次绑定或原子替换现有邮箱。 */
    void bindEmail(long userId, BindEmailRequestDTO request);

    Issue issuePasswordResetCode(String email, String clientIp);

    void resetPassword(ResetPasswordRequestDTO request);

    /** 管理员分页查询用户；会重新读取数据库角色，防止使用过期 Session 权限。 */
    PageResult<AdminUserVO> listAdminUsers(long operatorUserId, AdminUserQueryDTO query);

    /** 超级管理员授予或撤销目标账号的管理员角色。 */
    boolean changeUserRole(long operatorUserId, String targetAccount, String role);
}
