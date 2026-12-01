package com.lcq.usercenterbackend.user.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import java.io.Serializable;

@Data
public class UserLoginRequestDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 接受登录账号或当前绑定的邮箱。 */
    @NotBlank(message = "请填写账号或邮箱")
    private String username;

    @NotBlank(message = "密码不能为空")
    private String password;


}
