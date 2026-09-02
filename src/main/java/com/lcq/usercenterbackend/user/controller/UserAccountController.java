package com.lcq.usercenterbackend.user.controller;

import com.lcq.usercenterbackend.common.BaseResponse;
import com.lcq.usercenterbackend.common.PageResult;
import com.lcq.usercenterbackend.common.SessionConstants;
import com.lcq.usercenterbackend.common.exception.BusinessException;
import com.lcq.usercenterbackend.user.dto.*;
import com.lcq.usercenterbackend.user.error.UserErrorCodeEnum;
import com.lcq.usercenterbackend.user.service.UserAccountService;
import com.lcq.usercenterbackend.user.vo.CurrentUserVO;
import com.lcq.usercenterbackend.user.vo.LoginResultVO;
import com.lcq.usercenterbackend.user.vo.PublicUserVO;
import com.lcq.usercenterbackend.user.vo.RegisterUserVO;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;
import javax.validation.Valid;
import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api")
public class UserAccountController {

    private static final String LOGIN_TYPE_ACCOUNT = "account";

    private final UserAccountService userAccountService;

    public UserAccountController(UserAccountService userAccountService) {
        this.userAccountService = userAccountService;
    }

    @PostMapping("/login/account")
    public BaseResponse<LoginResultVO> login(
            @Valid @RequestBody UserLoginRequestDTO userLoginRequestDTO,
            HttpServletRequest request) {
        LoginResultDTO loginResult = userAccountService.login(
                userLoginRequestDTO.getUsername(),
                userLoginRequestDTO.getPassword()
        );

        HttpSession session = request.getSession(true);
        // 登录前后权限发生变化，更换 Session ID，防止 Session 固定攻击。
        request.changeSessionId();
        // Session 仅保存稳定、最小的用户标识，用户展示信息由 currentUser 实时查询。
        session.setAttribute(SessionConstants.LOGIN_USER_ID, loginResult.getUserId());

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
        userAccountService.register(
                userRegisterRequestDTO.getUsername(),
                userRegisterRequestDTO.getPassword(),
                userRegisterRequestDTO.getConfirm()
        );

        // 注册成功并不等于已经登录，因此仍返回 guest。
        RegisterUserVO registerUserVO = new RegisterUserVO(
                "ok",
                LOGIN_TYPE_ACCOUNT,
                "guest"
        );
        return BaseResponse.success(registerUserVO);
    }

    @GetMapping("/currentUser")
    public BaseResponse<CurrentUserVO> currentUser(HttpServletRequest request) {
        Long userId = getLoginUserId(request);
        CurrentUserDTO currentUser = userAccountService.getCurrentUser(userId);

        CurrentUserVO currentUserVO = new CurrentUserVO(
                String.valueOf(currentUser.getUserId()),
                currentUser.getNickname(),
                currentUser.getAvatarUrl(),
                currentUser.getAccess()
        );
        return BaseResponse.success(currentUserVO);
    }

    @PostMapping("/login/outLogin")
    public BaseResponse<Void> logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        return BaseResponse.success(null);
    }

    private Long getLoginUserId(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            throw new BusinessException(UserErrorCodeEnum.NOT_LOGGED_IN);
        }

        Object loginUserId = session.getAttribute(SessionConstants.LOGIN_USER_ID);
        if (!(loginUserId instanceof Long)) {
            throw new BusinessException(UserErrorCodeEnum.NOT_LOGGED_IN);
        }
        return (Long) loginUserId;
    }

    @GetMapping("/users/search")
    public BaseResponse<PageResult<PublicUserVO>> searchUsers(UserSearchRequestDTO request) {
        // GET 查询参数由 Spring 自动绑定到 DTO；校验在 Service 里做，与 register/login 风格一致。
        return BaseResponse.success(userAccountService.searchUsers(request));
    }

    @DeleteMapping("/account")
    public BaseResponse<Void> deleteUser(HttpServletRequest request) {
        // 1. 只信任 Session 里的登录态，绝不从请求参数里拿要删的目标
        Long userId = getLoginUserId(request);   // 复用现有方法，内部已校验 Long 类型

        // 2. 按 ID 逻辑删除
        userAccountService.deleteUser(userId);

        // 3. 删除成功后立刻让会话失效（复用 logout 第 92～96 行的写法）
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        return BaseResponse.success(null);
    }
}
