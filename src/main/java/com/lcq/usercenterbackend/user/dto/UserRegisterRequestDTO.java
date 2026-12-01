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

    /**
     * 必填的自定义昵称，去除首尾空白后保存，长度 1～30 个字符。
     */
    @NotBlank(message = "昵称不能为空")
    private String nickname;

    @NotBlank(message = "密码不能为空")
    private String password;

    @NotBlank(message = "确认密码不能为空")
    private String confirm;

    @NotBlank(message = "请填写注册邮箱")
    private String email;

    @NotBlank(message = "请先获取邮箱验证码")
    private String issueId;

    @NotBlank(message = "请填写邮箱验证码")
    private String code;

}
