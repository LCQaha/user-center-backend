package com.lcq.usercenterbackend.user.dto;

import lombok.Data;

import java.io.Serializable;

/** 直接绑定或更换当前账号的手机号，不包含短信验证码流程。 */
@Data
public class BindPhoneRequestDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String phone;
}
