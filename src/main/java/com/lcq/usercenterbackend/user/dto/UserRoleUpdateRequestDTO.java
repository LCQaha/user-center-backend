package com.lcq.usercenterbackend.user.dto;

import lombok.Data;

import java.io.Serializable;

/** 超级管理员授予或撤销管理员角色。 */
@Data
public class UserRoleUpdateRequestDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String role;
}
