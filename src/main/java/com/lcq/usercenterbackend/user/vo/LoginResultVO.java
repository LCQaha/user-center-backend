package com.lcq.usercenterbackend.user.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.io.Serializable;

/**
 * 登录请求的结果，不承载当前用户资料。
 */
@Data
@AllArgsConstructor
public class LoginResultVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 登录结果：ok 或 error。 */
    private String status;

    /** 登录方式：account 或 mobile，当前仅支持 account。 */
    private String type;

    /** 登录后的权限标识：admin、user 或 guest。 */
    private String currentAuthority;
}
