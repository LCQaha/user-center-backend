package com.lcq.usercenterbackend.user.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** 管理端封禁审计记录。 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AdminBanRecordVO {
    private Long id;
    private String reason;
    private String internalRemark;
    private LocalDateTime startAt;
    private LocalDateTime endAt;
    private String recordStatus;
    private Long operatorId;
    private Long revokedBy;
    private String revokedReason;
    private LocalDateTime revokedAt;
    private LocalDateTime createdAt;
}
