package com.lcq.usercenterbackend.user.controller;

import com.lcq.usercenterbackend.common.BaseResponse;
import com.lcq.usercenterbackend.mail.RegistrationEmailVerificationService.Issue;
import com.lcq.usercenterbackend.user.dto.ResetPasswordRequestDTO;
import com.lcq.usercenterbackend.user.service.UserAccountService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpServletRequest;
import javax.validation.Valid;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

@RestController
@RequiredArgsConstructor
@RequestMapping("/password/forgot")
public class PasswordRecoveryController {
    private final UserAccountService accounts;

    public record EmailRequest(@NotBlank @Size(max = 254) String email) {}

    @PostMapping("/email-code")
    public BaseResponse<Issue> sendCode(@Valid @RequestBody EmailRequest request, HttpServletRequest servletRequest) {
        return BaseResponse.success(accounts.issuePasswordResetCode(request.email(), servletRequest.getRemoteAddr()));
    }

    @PostMapping("/reset")
    public BaseResponse<Void> reset(@Valid @RequestBody ResetPasswordRequestDTO request) {
        accounts.resetPassword(request);
        return BaseResponse.success(null);
    }
}
