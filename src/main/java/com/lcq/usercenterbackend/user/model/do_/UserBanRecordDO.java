package com.lcq.usercenterbackend.user.model.do_;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/** 用户封禁记录；记录不会因解封而删除。 */
@Data
@TableName(value = "user_ban_record")
public class UserBanRecordDO implements Serializable {

    @TableField(exist = false)
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @TableField(value = "user_id")
    private Long userId;

    @TableField(value = "reason")
    private String reason;

    @TableField(value = "internal_remark")
    private String internalRemark;

    @TableField(value = "start_at")
    private LocalDateTime startAt;

    @TableField(value = "end_at")
    private LocalDateTime endAt;

    @TableField(value = "record_status")
    private Integer recordStatus;

    @TableField(value = "operator_id")
    private Long operatorId;

    @TableField(value = "revoked_by")
    private Long revokedBy;

    @TableField(value = "revoked_reason")
    private String revokedReason;

    @TableField(value = "revoked_at")
    private LocalDateTime revokedAt;

    @TableField(value = "created_at")
    private LocalDateTime createdAt;

    @TableField(value = "updated_at")
    private LocalDateTime updatedAt;
}
