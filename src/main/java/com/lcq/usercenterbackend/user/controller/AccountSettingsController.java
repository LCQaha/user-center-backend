package com.lcq.usercenterbackend.user.controller;

import com.lcq.usercenterbackend.common.BaseResponse;
import com.lcq.usercenterbackend.common.exception.BusinessException;
import com.lcq.usercenterbackend.security.LoginUserPrincipal;
import com.lcq.usercenterbackend.user.dto.AccountProfileUpdateRequestDTO;
import com.lcq.usercenterbackend.user.dto.BindEmailRequestDTO;
import com.lcq.usercenterbackend.user.dto.BindEmailCodeRequestDTO;
import com.lcq.usercenterbackend.mail.RegistrationEmailVerificationService.Issue;

import javax.servlet.http.HttpServletRequest;
import javax.validation.Valid;
import com.lcq.usercenterbackend.user.dto.BindPhoneRequestDTO;
import com.lcq.usercenterbackend.user.dto.ChangePasswordRequestDTO;
import com.lcq.usercenterbackend.user.error.UserErrorCodeEnum;
import com.lcq.usercenterbackend.user.service.UserAccountService;
import com.lcq.usercenterbackend.user.vo.AccountProfileVO;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 当前登录用户的资料、安全与联系方式设置。 */
@RestController
@RequestMapping("/account")
public class AccountSettingsController {

    private final UserAccountService userAccountService;

    public AccountSettingsController(UserAccountService userAccountService) {
        this.userAccountService = userAccountService;
    }

    @GetMapping("/profile")
    public BaseResponse<AccountProfileVO> getProfile(
            @AuthenticationPrincipal LoginUserPrincipal loginUser) {
        return BaseResponse.success(
                userAccountService.getAccountProfile(requireUserId(loginUser)));
    }

    @PatchMapping("/profile")
    public BaseResponse<Void> updateProfile(
            @AuthenticationPrincipal LoginUserPrincipal loginUser,
            @RequestBody AccountProfileUpdateRequestDTO request) {
        userAccountService.updateProfile(requireUserId(loginUser), request);
        return BaseResponse.success(null);
    }

    @PostMapping("/password")
    public BaseResponse<Void> changePassword(
            @AuthenticationPrincipal LoginUserPrincipal loginUser,
            @RequestBody ChangePasswordRequestDTO request) {
        userAccountService.changePassword(requireUserId(loginUser), request);
        return BaseResponse.success(null);
    }

    @PostMapping("/phone")
    public BaseResponse<Void> bindPhone(
            @AuthenticationPrincipal LoginUserPrincipal loginUser,
            @RequestBody BindPhoneRequestDTO request) {
        userAccountService.bindPhone(requireUserId(loginUser), request.getPhone());
        return BaseResponse.success(null);
    }

    @DeleteMapping("/phone")
    public BaseResponse<Void> unbindPhone(
            @AuthenticationPrincipal LoginUserPrincipal loginUser) {
        userAccountService.unbindPhone(requireUserId(loginUser));
        return BaseResponse.success(null);
    }

    @PostMapping("/email/code")
    public BaseResponse<Issue> sendBindingCode(@AuthenticationPrincipal LoginUserPrincipal loginUser,
            @Valid @RequestBody BindEmailCodeRequestDTO request, HttpServletRequest servletRequest) {
        return BaseResponse.success(userAccountService.issueBindingCode(requireUserId(loginUser),
                request.email(), request.password(), servletRequest.getRemoteAddr()));
    }

    @PostMapping("/email")
    public BaseResponse<Void> bindEmail(@AuthenticationPrincipal LoginUserPrincipal loginUser,
            @Valid @RequestBody BindEmailRequestDTO request) {
        userAccountService.bindEmail(requireUserId(loginUser), request);
        return BaseResponse.success(null);
    }

    private long requireUserId(LoginUserPrincipal loginUser) {
        if (loginUser == null) {
            throw new BusinessException(UserErrorCodeEnum.NOT_LOGGED_IN);
        }
        return loginUser.getUserId();
    }
}
