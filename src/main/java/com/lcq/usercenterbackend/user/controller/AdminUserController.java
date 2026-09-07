package com.lcq.usercenterbackend.user.controller;

import com.lcq.usercenterbackend.common.BaseResponse;
import com.lcq.usercenterbackend.common.PageResult;
import com.lcq.usercenterbackend.common.exception.BusinessException;
import com.lcq.usercenterbackend.security.LoginUserPrincipal;
import com.lcq.usercenterbackend.user.dto.AdminUserQueryDTO;
import com.lcq.usercenterbackend.user.dto.BanUserRequestDTO;
import com.lcq.usercenterbackend.user.dto.UnbanUserRequestDTO;
import com.lcq.usercenterbackend.user.dto.UserRoleUpdateRequestDTO;
import com.lcq.usercenterbackend.user.error.UserErrorCodeEnum;
import com.lcq.usercenterbackend.user.service.UserAccountService;
import com.lcq.usercenterbackend.user.service.UserBanService;
import com.lcq.usercenterbackend.user.vo.AdminBanRecordVO;
import com.lcq.usercenterbackend.user.vo.AdminUserVO;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.util.List;

/** 管理员用户查询与超级管理员角色维护。 */
@RestController
@RequestMapping("/admin/users")
public class AdminUserController {

    private final UserAccountService userAccountService;
    private final UserBanService userBanService;

    public AdminUserController(
            UserAccountService userAccountService, UserBanService userBanService) {
        this.userAccountService = userAccountService;
        this.userBanService = userBanService;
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

    @PostMapping("/{userid}/ban")
    public BaseResponse<Void> banUser(
            @AuthenticationPrincipal LoginUserPrincipal loginUser,
            @PathVariable String userid,
            @Valid @RequestBody BanUserRequestDTO request) {
        userBanService.banUser(requireUserId(loginUser), userid, request);
        return BaseResponse.success(null);
    }

    @PostMapping("/{userid}/unban")
    public BaseResponse<Void> unbanUser(
            @AuthenticationPrincipal LoginUserPrincipal loginUser,
            @PathVariable String userid,
            @Valid @RequestBody UnbanUserRequestDTO request) {
        userBanService.unbanUser(requireUserId(loginUser), userid, request);
        return BaseResponse.success(null);
    }

    @GetMapping("/{userid}/ban-records")
    public BaseResponse<List<AdminBanRecordVO>> listBanRecords(
            @AuthenticationPrincipal LoginUserPrincipal loginUser,
            @PathVariable String userid) {
        return BaseResponse.success(userBanService.listBanRecords(
                requireUserId(loginUser), userid));
    }

    private long requireUserId(LoginUserPrincipal loginUser) {
        if (loginUser == null) {
            throw new BusinessException(UserErrorCodeEnum.NOT_LOGGED_IN);
        }
        return loginUser.getUserId();
    }
}
