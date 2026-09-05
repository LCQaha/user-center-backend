package com.lcq.usercenterbackend.user.dto;

import lombok.Data;

import java.io.Serializable;

/** 修改当前账号密码。 */
@Data
public class ChangePasswordRequestDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String oldPassword;
    private String newPassword;
    private String confirm;
}
