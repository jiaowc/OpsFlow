-- 用户凭证版本号：改密码、管理员重置密码、重置或解绑两步验证、更换验证器时加 1。
-- 登录时把当时的值记进会话，每次请求比对，不一致就作废该会话（让其他已登录的会话失效）。
-- MySQL 没有 ADD COLUMN IF NOT EXISTS：先查 information_schema，列已存在时跳过，重复执行不报错。

SET @opsflow_has_credential_version := (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'user' AND COLUMN_NAME = 'credential_version'
);
SET @opsflow_v9_ddl := IF(@opsflow_has_credential_version = 0,
    'ALTER TABLE `user` ADD COLUMN `credential_version` int NOT NULL DEFAULT ''0'' COMMENT ''凭证版本号：改密码、重置两步验证等操作时加 1，用于作废其他会话'' AFTER `source`',
    'SELECT 1');
PREPARE opsflow_v9_stmt FROM @opsflow_v9_ddl;
EXECUTE opsflow_v9_stmt;
DEALLOCATE PREPARE opsflow_v9_stmt;
