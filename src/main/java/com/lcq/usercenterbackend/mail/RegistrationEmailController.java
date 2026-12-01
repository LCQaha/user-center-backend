package com.lcq.usercenterbackend.mail;

import com.lcq.usercenterbackend.common.BaseResponse;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import javax.validation.Valid;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

@RestController
public class RegistrationEmailController {
    private final RegistrationEmailVerificationService verification;

    public RegistrationEmailController(RegistrationEmailVerificationService verification) {
        this.verification = verification;
    }

    public record SendRequest(@NotBlank @Size(max = 254) String email) {}

    @PostMapping("/register/email-code")
    public BaseResponse<RegistrationEmailVerificationService.Issue> send(
            @Valid @RequestBody SendRequest body, HttpServletRequest request) {
        return BaseResponse.success(verification.issue(body.email(), request.getRemoteAddr()));
    }

}
