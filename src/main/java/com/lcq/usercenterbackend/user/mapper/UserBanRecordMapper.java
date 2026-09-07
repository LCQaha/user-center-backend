package com.lcq.usercenterbackend.user.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lcq.usercenterbackend.user.model.do_.UserBanRecordDO;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

/** 用户封禁记录 Mapper。 */
public interface UserBanRecordMapper extends BaseMapper<UserBanRecordDO> {

    /** 查询用户最近一条指定为生效状态的封禁记录。 */
    UserBanRecordDO selectLatestActiveByUserId(
            @Param("userId") long userId,
            @Param("activeStatus") int activeStatus);

    /** 按封禁开始时间倒序查询用户的完整封禁历史。 */
    List<UserBanRecordDO> selectHistoryByUserId(@Param("userId") long userId);

    /** 仅当记录仍在生效时，将其更新为管理员手动解除。 */
    int revokeActiveRecord(
            @Param("recordId") long recordId,
            @Param("activeStatus") int activeStatus,
            @Param("revokedStatus") int revokedStatus,
            @Param("operatorId") long operatorId,
            @Param("reason") String reason,
            @Param("revokedAt") LocalDateTime revokedAt);

    /** 仅当记录仍在生效时，将其更新为到期状态。 */
    int expireActiveRecord(
            @Param("recordId") long recordId,
            @Param("activeStatus") int activeStatus,
            @Param("expiredStatus") int expiredStatus);
}
