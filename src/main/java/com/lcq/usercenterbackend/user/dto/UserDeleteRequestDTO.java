package com.lcq.usercenterbackend.user.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 永久注销当前账号的确认请求。
 *
 * <p>注销是不可逆操作，前端必须同时提交当前密码与固定确认词 DELETE，
 * 后端双重校验通过后才执行逻辑删除。</p>
 */
@Data
public class UserDeleteRequestDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 当前登录账号的密码，用于确认账号所有权。 */
    private String password;

    /** 永久注销确认词，必须等于 DELETE。 */
    private String confirmation;
}
