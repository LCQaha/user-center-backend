package com.lcq.usercenterbackend.user.dto;

import lombok.Data;

import java.io.Serializable;

/** 直接绑定或更换当前账号的邮箱，不包含邮件验证码流程。 */
@Data
public class BindEmailRequestDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String email;
}
