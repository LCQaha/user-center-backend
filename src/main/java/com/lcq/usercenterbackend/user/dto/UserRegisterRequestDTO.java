package com.lcq.usercenterbackend.user.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import java.io.Serializable;

@Data
public class UserRegisterRequestDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 可选的自定义账号；为空时由系统根据用户 ID 生成。
     */
    private String username;

    @NotBlank(message = "密码不能为空")
    private String password;

    @NotBlank(message = "确认密码不能为空")
    private String confirm;

}
