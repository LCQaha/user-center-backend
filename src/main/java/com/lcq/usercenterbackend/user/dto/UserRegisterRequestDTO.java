package com.lcq.usercenterbackend.user.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Pattern;
import java.io.Serializable;

@Data
public class UserRegisterRequestDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotBlank(message = "账号不能为空")
    @Pattern(
            regexp = "^[a-zA-Z][a-zA-Z0-9_]{3,19}$",
            message = "账号格式不正确"
    )
    private String username;

    @NotBlank(message = "密码不能为空")
    private String password;

    @NotBlank(message = "确认密码不能为空")
    private String confirm;

}
