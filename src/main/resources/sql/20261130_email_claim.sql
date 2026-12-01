-- Apply in the same database as user_account, before enabling writes with the new version.
SET @email_version_ddl = IF(
    EXISTS (SELECT 1 FROM information_schema.columns
            WHERE table_schema = DATABASE() AND table_name = 'user_account'
              AND column_name = 'email_binding_version'),
    'DO 0',
    'ALTER TABLE user_account ADD COLUMN email_binding_version BIGINT NOT NULL DEFAULT 0'
);
PREPARE email_version_stmt FROM @email_version_ddl;
EXECUTE email_version_stmt;
DEALLOCATE PREPARE email_version_stmt;

CREATE TABLE IF NOT EXISTS user_email_claim (
    mailbox_hash BINARY(32) NOT NULL PRIMARY KEY COMMENT '规范化收件箱的 SHA-256',
    user_id BIGINT UNSIGNED NOT NULL COMMENT '首次占用收件箱的账号 ID'
) ENGINE=InnoDB COMMENT='邮箱历史占用';

-- Skip only identical claims. A legacy collision between owners aborts the entire INSERT.
-- Include soft-deleted accounts if they still have an address.
INSERT INTO user_email_claim (mailbox_hash, user_id)
SELECT candidate.mailbox_hash, candidate.id
FROM (
    SELECT id, UNHEX(SHA2(CASE
        WHEN LOCATE('@', address) > 0
          AND BINARY SUBSTRING(address, LOCATE('@', address) + 1) IN ('gmail.com', 'googlemail.com')
            THEN CONCAT(REPLACE(SUBSTRING_INDEX(SUBSTRING_INDEX(address, '@', 1), '+', 1), '.', ''), '@gmail.com')
        ELSE address
    END, 256)) AS mailbox_hash
    FROM (
        SELECT id, LOWER(TRIM(CONVERT(email USING utf8mb4))) AS address
        FROM user_account WHERE email IS NOT NULL AND TRIM(email) <> ''
    ) AS existing_email
) AS candidate
LEFT JOIN user_email_claim AS claim
    ON claim.mailbox_hash = candidate.mailbox_hash AND claim.user_id = candidate.id
WHERE claim.mailbox_hash IS NULL;
