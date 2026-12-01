package com.lcq.usercenterbackend.user.dto;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

public record BindEmailCodeRequestDTO(
        @NotBlank @Size(max = 254) String email,
        @NotBlank @Size(max = 72) String password) {}
