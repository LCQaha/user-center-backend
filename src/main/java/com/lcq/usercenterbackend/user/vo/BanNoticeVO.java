package com.lcq.usercenterbackend.user.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** 被封禁用户可见的信息，不包含操作者和内部备注。 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class BanNoticeVO {
    private String reason;
    private LocalDateTime startAt;
    private LocalDateTime endAt;
    private boolean permanent;
}
