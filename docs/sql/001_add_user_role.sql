-- 权限框架数据库迁移（MySQL 5.7+）
-- 执行前请先备份，并在测试环境验证。应用代码上线前必须先执行本迁移。
-- 15 是项目约定的超级管理员业务编码，不是 TINYINT 的最大值。

ALTER TABLE user_account
    ADD COLUMN user_role TINYINT UNSIGNED NOT NULL DEFAULT 0
        COMMENT '角色：0普通用户，1管理员，15超级管理员'
        AFTER status;

-- 将指定账号提升为首个管理员时，明确填写账号后单独执行：
-- UPDATE user_account SET user_role = 1 WHERE user_account = 'your_admin_account';

-- 将指定账号提升为超级管理员时，明确填写账号后单独执行：
-- UPDATE user_account SET user_role = 15 WHERE user_account = 'your_super_admin_account';

SELECT id, user_account, status, user_role
FROM user_account
ORDER BY id;
