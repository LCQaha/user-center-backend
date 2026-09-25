package com.lcq.usercenterbackend.user.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 登录成功后返回给控制层的最小结果。
 *
 * <p>带出 {@code userAccount} 是为了构造登录态索引：启用 Redis 共享登录态后，
 * Spring Session 按主体名（也就是账号）建立索引，封禁时才能跨实例找到并失效
 * 该用户的全部会话。
 *
 * @author lcq
 * @version 1.0
 */
@Data
@AllArgsConstructor
public class LoginResultDTO {

    private Long userId;
    private String access;
    private String userAccount;
}
