package com.lcq.usercenterbackend.user.dto;

import lombok.Data;

import java.io.Serializable;

/** 管理端用户列表筛选条件。 */
@Data
public class AdminUserQueryDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String userid;
    private String nickname;
    private String role;
    private Integer status;
    private Long current = 1L;
    private Long pageSize = 10L;
}
