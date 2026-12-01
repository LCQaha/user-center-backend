package com.lcq.usercenterbackend.user.dto;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

public record ResetPasswordRequestDTO(
        @NotBlank @Size(max = 254) String email,
        @NotBlank @Size(max = 32) String issueId,
        @NotBlank @Size(max = 6) String code,
        @NotBlank @Size(max = 72) String newPassword,
        @NotBlank @Size(max = 72) String confirm) {}
