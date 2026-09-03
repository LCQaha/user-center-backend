package com.lcq.usercenterbackend.user.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.io.Serializable;

/**
 * @author lcq
 * @version 1.0
 */
@Data
@AllArgsConstructor
public class RegisterUserVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 登录结果：ok 或 error。
     */
    private String status;

    /**
     * 登录方式：account 或 mobile。
     * 当前后端只支持 account。
     */
    private String type;

    /**
     * 当前权限：admin、user 或 guest。
     */
    private String currentAuthority;

    /**
     * 最终登录账号；未指定自定义账号时为用户 ID + 100000。
     */
    private String username;
}
