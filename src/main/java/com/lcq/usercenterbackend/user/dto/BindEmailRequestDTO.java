package com.lcq.usercenterbackend.user.dto;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

public record BindEmailRequestDTO(
        @NotBlank @Size(max = 254) String email,
        @NotBlank @Size(max = 72) String password,
        @NotBlank @Size(max = 32) String issueId,
        @NotBlank @Size(max = 6) String code) {}
