-- 上线任务「回滚」：由回滚生成的新任务记下原任务 ID，详情页双向显示（回滚自哪个任务 / 被哪些任务回滚）。
-- 只有企业版写这一列；普通任务和社区版一直为空。原任务删除后保留 ID，不加外键。
-- MySQL 没有 ADD COLUMN / ADD INDEX IF NOT EXISTS：先查 information_schema，已存在时跳过，重复执行不报错。

SET @opsflow_has_rollback_of := (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'deploy_task' AND COLUMN_NAME = 'rollback_of_task_id'
);
SET @opsflow_v12_col_ddl := IF(@opsflow_has_rollback_of = 0,
    'ALTER TABLE `deploy_task` ADD COLUMN `rollback_of_task_id` bigint DEFAULT NULL COMMENT ''回滚来源：由「回滚」生成时为原上线任务 ID，否则为空'' AFTER `deploy_parallelism`',
    'SELECT 1');
PREPARE opsflow_v12_col_stmt FROM @opsflow_v12_col_ddl;
EXECUTE opsflow_v12_col_stmt;
DEALLOCATE PREPARE opsflow_v12_col_stmt;

SET @opsflow_has_rollback_of_idx := (
    SELECT COUNT(*) FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'deploy_task' AND INDEX_NAME = 'idx_deploy_task_rollback_of'
);
SET @opsflow_v12_idx_ddl := IF(@opsflow_has_rollback_of_idx = 0,
    'ALTER TABLE `deploy_task` ADD INDEX `idx_deploy_task_rollback_of` (`rollback_of_task_id`)',
    'SELECT 1');
PREPARE opsflow_v12_idx_stmt FROM @opsflow_v12_idx_ddl;
EXECUTE opsflow_v12_idx_stmt;
DEALLOCATE PREPARE opsflow_v12_idx_stmt;
