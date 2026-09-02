package com.lcq.usercenterbackend.user.vo;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 日常搜索中对外可见的公开用户信息。
 * 只包含登录账号、昵称、头像，类型上就不存在泄露敏感字段的可能。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PublicUserVO {

    /**
     * 登录账号，对应 user_account 表的 user_account 字段。
     * JSON 字段名为 userid（与 CurrentUserVO 的约定保持一致）。
     */
    @JsonProperty("userid")
    private String userAccount;

    private String nickname;

    private String avatarUrl;
}