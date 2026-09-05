package com.lcq.usercenterbackend.user.vo;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 管理端用户列表行；有意排除密码、手机号和邮箱。 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AdminUserVO {

    @JsonProperty("userid")
    private String userAccount;

    private String nickname;
    private String avatarUrl;
    private Integer gender;
    private String role;
    private Integer status;
    private String createdAt;
    private String lastLoginAt;
}
