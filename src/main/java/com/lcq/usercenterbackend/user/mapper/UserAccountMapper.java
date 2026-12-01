package com.lcq.usercenterbackend.user.mapper;

import com.lcq.usercenterbackend.user.model.do_.UserAccountDO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lcq.usercenterbackend.mail.RegistrationEmailAddress;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
* @author Lenovo
* @description 针对表【user_account(用户账户表)】的数据库操作Mapper
* @createDate 2026-08-28 16:12:02
* @Entity com.lcq.usercenterbackend.entity.UserAccountDO
*/

public interface UserAccountMapper extends BaseMapper<UserAccountDO> {

    @Select("SELECT CASE WHEN deleted_at IS NULL THEN status ELSE 2 END FROM user_account WHERE id = #{id} FOR UPDATE")
    Integer lockSessionOwnerStatus(@Param("id") long id);

    @Select("SELECT user_id FROM user_email_claim WHERE mailbox_hash = UNHEX(SHA2(#{key}, 256))")
    Long findMailboxOwner(@Param("key") String mailboxKey);

    default boolean isEmailClaimedByOther(String email, Long userId) {
        Long owner = findMailboxOwner(RegistrationEmailAddress.mailboxKey(email));
        return owner != null && !owner.equals(userId);
    }

    @Insert("INSERT INTO user_email_claim (mailbox_hash, user_id) VALUES (UNHEX(SHA2(#{key}, 256)), #{id}) " +
            "ON DUPLICATE KEY UPDATE user_id = user_email_claim.user_id")
    void retainMailboxOwner(@Param("key") String mailboxKey, @Param("id") long userId);

    @Select("SELECT user_id FROM user_email_claim WHERE mailbox_hash = UNHEX(SHA2(#{key}, 256)) FOR UPDATE")
    Long lockMailboxOwner(@Param("key") String mailboxKey);

    /** 在账号写事务中执行。重复占用会锁住已有行，并按最新 owner 判定，绝不覆盖。 */
    default boolean claimEmail(long userId, String email) {
        String key = RegistrationEmailAddress.mailboxKey(email);
        retainMailboxOwner(key, userId);
        return Long.valueOf(userId).equals(lockMailboxOwner(key));
    }
}




