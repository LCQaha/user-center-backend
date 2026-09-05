package com.lcq.usercenterbackend.user.vo;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 账户设置页需要的当前用户完整资料。 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AccountProfileVO {

    @JsonProperty("userid")
    private String userAccount;

    private String name;
    private String avatar;
    private String access;
    private Integer gender;
    private Integer status;
    private String phone;
    private String email;
    private String createdAt;
    private String lastLoginAt;
}
