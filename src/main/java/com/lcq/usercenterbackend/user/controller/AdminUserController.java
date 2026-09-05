package com.lcq.usercenterbackend.user.controller;

import com.lcq.usercenterbackend.common.BaseResponse;
import com.lcq.usercenterbackend.common.PageResult;
import com.lcq.usercenterbackend.common.exception.BusinessException;
import com.lcq.usercenterbackend.security.LoginUserPrincipal;
import com.lcq.usercenterbackend.user.dto.AdminUserQueryDTO;
import com.lcq.usercenterbackend.user.dto.UserRoleUpdateRequestDTO;
import com.lcq.usercenterbackend.user.error.UserErrorCodeEnum;
import com.lcq.usercenterbackend.user.service.UserAccountService;
import com.lcq.usercenterbackend.user.vo.AdminUserVO;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 管理员用户查询与超级管理员角色维护。 */
@RestController
@RequestMapping("/api/admin/users")
public class AdminUserController {

    private final UserAccountService userAccountService;

    public AdminUserController(UserAccountService userAccountService) {
        this.userAccountService = userAccountService;
    }

    @GetMapping
    public BaseResponse<PageResult<AdminUserVO>> listUsers(
            @AuthenticationPrincipal LoginUserPrincipal loginUser,
            AdminUserQueryDTO query) {
        return BaseResponse.success(
                userAccountService.listAdminUsers(requireUserId(loginUser), query));
    }

    @PostMapping("/{userid}/role")
    public BaseResponse<Void> changeRole(
            @AuthenticationPrincipal LoginUserPrincipal loginUser,
            @PathVariable String userid,
            @RequestBody UserRoleUpdateRequestDTO request) {
        userAccountService.changeUserRole(
                requireUserId(loginUser), userid, request.getRole());
        return BaseResponse.success(null);
    }

    private long requireUserId(LoginUserPrincipal loginUser) {
        if (loginUser == null) {
            throw new BusinessException(UserErrorCodeEnum.NOT_LOGGED_IN);
        }
        return loginUser.getUserId();
    }
}
