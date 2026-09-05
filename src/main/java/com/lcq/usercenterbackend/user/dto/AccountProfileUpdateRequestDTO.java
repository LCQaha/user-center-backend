package com.lcq.usercenterbackend.user.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.io.Serializable;

/** 当前用户可修改的公开资料。所有字段均可选，但请求至少要提供一项。 */
@Data
public class AccountProfileUpdateRequestDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 对外沿用 userid 字段名，实际表示可修改的登录账号。 */
    @JsonProperty("userid")
    private String userAccount;

    private String nickname;
    private Integer gender;
    private String avatarUrl;
}
