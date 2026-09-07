CREATE TABLE IF NOT EXISTS `user_ban_record` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '封禁记录ID',
    `user_id` BIGINT NOT NULL COMMENT '被封禁用户ID',
    `reason` VARCHAR(500) NOT NULL COMMENT '向用户展示的封禁原因',
    `internal_remark` VARCHAR(1000) DEFAULT NULL COMMENT '仅管理员可见的内部备注',
    `start_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '封禁开始时间',
    `end_at` DATETIME DEFAULT NULL COMMENT '封禁结束时间，NULL表示永久封禁',
    `record_status` TINYINT NOT NULL DEFAULT 0 COMMENT '0生效中，1已解除，2已到期',
    `operator_id` BIGINT NOT NULL COMMENT '执行封禁的管理员ID',
    `revoked_by` BIGINT DEFAULT NULL COMMENT '解除封禁的管理员ID',
    `revoked_reason` VARCHAR(500) DEFAULT NULL COMMENT '解除封禁原因',
    `revoked_at` DATETIME DEFAULT NULL COMMENT '解除封禁时间',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    KEY `idx_ban_user_status` (`user_id`, `record_status`),
    KEY `idx_ban_end_at` (`record_status`, `end_at`),
    KEY `idx_ban_operator` (`operator_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户封禁记录表';
