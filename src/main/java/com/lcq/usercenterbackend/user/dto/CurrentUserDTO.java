package com.lcq.usercenterbackend.user.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 当前登录用户在应用层使用的数据。
 */
@Data
@AllArgsConstructor
public class CurrentUserDTO {

    private Long userId;
    private String userAccount;
    private String nickname;
    private String avatarUrl;
    private String access;
}
