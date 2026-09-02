package com.lcq.usercenterbackend.user.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 日常搜索其他用户的查询参数。
 * userid（登录账号，对应 user_account 表的 user_account 字段）精确匹配、
 * nickname 模糊匹配；分页参数缺省为第 1 页、每页 10 条。
 */
@Data
public class UserSearchRequestDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 登录账号，对应 user_account 表的 user_account 字段。
     * 字段名与 GET 查询参数 userid 保持一致：
     * Spring 参数绑定按属性名精确匹配，不做驼峰转换。
     */
    private String userid;

    private String nickname;

    private Long current = 1L;

    private Long pageSize = 10L;
}