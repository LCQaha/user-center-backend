package com.lcq.usercenterbackend.security.session;

import javax.servlet.http.HttpSession;

/**
 * 登录态索引：把「用户账号」映射到该用户的会话集合。
 *
 * <p>存在的唯一目的是在封禁、改权限、注销等场景下，一次性失效某个用户的全部登录态。
 * 内存与 Redis 两种存储各有一个实现，{@code UserSessionService} 按当前生效的
 * 存储选出对应实现。
 *
 * <p>键用账号而不是用户 ID：Spring Session 自带的索引按「主体名」建立，
 * 而主体名就是登录账号（见 {@code LoginUserPrincipal#getName()}），
 * 这样 Redis 实现可以直接复用框架索引，无需自己维护一套。
 */
public interface SessionIndex {

    /** 记录某个会话属于哪个账号；重复登记同一会话时覆盖旧的归属关系。 */
    void register(String userAccount, HttpSession session);

    /** 失效某个账号的全部会话。 */
    void expireAll(String userAccount);

    /** 会话正常退出或自然过期时，把它从索引里移除。 */
    void unregister(String sessionId);

    /** 当前生效的存储类型，用于日志与排障。 */
    String storeType();
}
