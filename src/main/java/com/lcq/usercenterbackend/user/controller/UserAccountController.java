package com.lcq.usercenterbackend.user.controller;

import com.lcq.usercenterbackend.common.BaseResponse;
import com.lcq.usercenterbackend.common.PageResult;
import com.lcq.usercenterbackend.common.exception.BusinessException;
import com.lcq.usercenterbackend.security.LoginUserPrincipal;
import com.lcq.usercenterbackend.security.UserSessionService;
import com.lcq.usercenterbackend.user.dto.*;
import com.lcq.usercenterbackend.user.error.UserErrorCodeEnum;
import com.lcq.usercenterbackend.user.model.enums.UserRoleEnum;
import com.lcq.usercenterbackend.user.service.UserAccountService;
import com.lcq.usercenterbackend.user.vo.CurrentUserVO;
import com.lcq.usercenterbackend.user.vo.LoginResultVO;
import com.lcq.usercenterbackend.user.vo.PublicUserVO;
import com.lcq.usercenterbackend.user.vo.RegisterUserVO;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import javax.validation.Valid;
import java.util.Collections;

@RestController
public class UserAccountController {

    private static final String LOGIN_TYPE_ACCOUNT = "account";

    private final UserAccountService userAccountService;
    private final CsrfTokenRepository csrfTokenRepository;
    private final UserSessionService userSessionService;

    public UserAccountController(UserAccountService userAccountService,
                                 CsrfTokenRepository csrfTokenRepository,
                                 UserSessionService userSessionService) {
        this.userAccountService = userAccountService;
        this.csrfTokenRepository = csrfTokenRepository;
        this.userSessionService = userSessionService;
    }

    @PostMapping("/login/account")
    public BaseResponse<LoginResultVO> login(
            @Valid @RequestBody UserLoginRequestDTO userLoginRequestDTO,
            HttpServletRequest request,
            HttpServletResponse response) {
        LoginResultDTO loginResult = userAccountService.login(
                userLoginRequestDTO.getUsername(),
                userLoginRequestDTO.getPassword()
        );

        UserRoleEnum role = UserRoleEnum.fromAccess(loginResult.getAccess())
                .orElseThrow(() -> new BusinessException(
                        UserErrorCodeEnum.ACCOUNT_UNAVAILABLE));

        // CSRF 校验阶段通常已经建立 Session；这里确保 Session 存在。
        HttpSession session = request.getSession(true);
        // 同一浏览器重复登录时先移除旧 Session ID 的索引。
        userSessionService.unregister(session.getId());
        // 登录前后权限发生变化，更换 Session ID，防止 Session 固定攻击。
        request.changeSessionId();

        LoginUserPrincipal principal = new LoginUserPrincipal(
                loginResult.getUserId(), role, loginResult.getUserAccount());
        UsernamePasswordAuthenticationToken authentication =
                new UsernamePasswordAuthenticationToken(
                        principal,
                        null,
                        Collections.singletonList(
                                new SimpleGrantedAuthority(role.getAuthority()))
                );
        authentication.setDetails(
                new WebAuthenticationDetailsSource().buildDetails(request));

        // 放入 Spring Security 上下文；请求结束时框架会自动保存到 HttpSession。
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();
        securityContext.setAuthentication(authentication);
        SecurityContextHolder.setContext(securityContext);
        userSessionService.register(
                loginResult.getUserAccount(), request.getSession(false));

        // 身份发生变化后废弃匿名阶段的 CSRF Token，客户端需重新获取。
        csrfTokenRepository.saveToken(null, request, response);

        LoginResultVO loginResultVO = new LoginResultVO(
                "ok",
                LOGIN_TYPE_ACCOUNT,
                loginResult.getAccess()
        );
        return BaseResponse.success(loginResultVO);
    }

    @PostMapping("/register")
    public BaseResponse<RegisterUserVO> register(
            @Valid @RequestBody UserRegisterRequestDTO userRegisterRequestDTO) {
        RegisterResultDTO registerResult = userAccountService.register(
                userRegisterRequestDTO.getUsername(),
                userRegisterRequestDTO.getNickname(),
                userRegisterRequestDTO.getPassword(),
                userRegisterRequestDTO.getConfirm()
        );

        // 注册成功并不等于已经登录，因此仍返回 guest。
        RegisterUserVO registerUserVO = new RegisterUserVO(
                "ok",
                LOGIN_TYPE_ACCOUNT,
                "guest",
                registerResult.getUserAccount()
        );
        return BaseResponse.success(registerUserVO);
    }

    @GetMapping("/currentUser")
    public BaseResponse<CurrentUserVO> currentUser(
            @AuthenticationPrincipal LoginUserPrincipal loginUser) {
        CurrentUserDTO currentUser = userAccountService.getCurrentUser(
                requireLoginUser(loginUser).getUserId());

        CurrentUserVO currentUserVO = new CurrentUserVO(
                currentUser.getUserAccount(),
                currentUser.getNickname(),
                currentUser.getAvatarUrl(),
                currentUser.getAccess()
        );
        return BaseResponse.success(currentUserVO);
    }

    @PostMapping("/login/outLogin")
    public BaseResponse<Void> logout(HttpServletRequest request,
                                     HttpServletResponse response) {
        HttpSession session = request.getSession(false);
        csrfTokenRepository.saveToken(null, request, response);
        if (session != null) {
            session.invalidate();
        }
        SecurityContextHolder.clearContext();
        return BaseResponse.success(null);
    }

    @GetMapping("/users/search")
    public BaseResponse<PageResult<PublicUserVO>> searchUsers(UserSearchRequestDTO request) {
        // GET 查询参数由 Spring 自动绑定到 DTO；校验在 Service 里做，与 register/login 风格一致。
        return BaseResponse.success(userAccountService.searchUsers(request));
    }

    @DeleteMapping("/account")
    public BaseResponse<Void> deleteUser(
            @AuthenticationPrincipal LoginUserPrincipal loginUser,
            @RequestBody UserDeleteRequestDTO deleteRequest,
            HttpServletRequest request,
            HttpServletResponse response) {
        // 1. 只信任由 Session 恢复出的当前身份，绝不从请求参数里拿要删的目标
        Long userId = requireLoginUser(loginUser).getUserId();

        // 2. 注销是不可逆操作，Service 会双重确认：当前密码 + 固定确认词 DELETE
        userAccountService.deleteUser(
                userId,
                deleteRequest.getPassword(),
                deleteRequest.getConfirmation());

        // 3. 删除成功后立刻让会话失效（复用 logout 的写法）
        HttpSession session = request.getSession(false);
        csrfTokenRepository.saveToken(null, request, response);
        if (session != null) {
            session.invalidate();
        }
        SecurityContextHolder.clearContext();
        return BaseResponse.success(null);
    }

    private LoginUserPrincipal requireLoginUser(LoginUserPrincipal loginUser) {
        if (loginUser == null) {
            throw new BusinessException(UserErrorCodeEnum.NOT_LOGGED_IN);
        }
        return loginUser;
    }
}
