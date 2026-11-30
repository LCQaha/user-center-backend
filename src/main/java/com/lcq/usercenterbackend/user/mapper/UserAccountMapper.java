package com.lcq.usercenterbackend.user.mapper;

import com.lcq.usercenterbackend.user.model.do_.UserAccountDO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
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
}




