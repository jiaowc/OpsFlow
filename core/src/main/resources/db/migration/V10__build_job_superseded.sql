-- 上线任务 CD 模块作废时间：上线任务解锁时，解锁前建出的 CD 模块记下作废时间，之后的调度、重试、聚合都不再看它们，
-- 重新审批后发布按当前模块重建。只有企业版写这一列；社区版和普通流水线 Job 一直为空。
-- MySQL 没有 ADD COLUMN IF NOT EXISTS：先查 information_schema，列已存在时跳过，重复执行不报错。

SET @opsflow_has_superseded_at := (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'build_job' AND COLUMN_NAME = 'superseded_at'
);
SET @opsflow_v10_ddl := IF(@opsflow_has_superseded_at = 0,
    'ALTER TABLE `build_job` ADD COLUMN `superseded_at` datetime DEFAULT NULL COMMENT ''作废时间：上线任务解锁时作废解锁前的 CD 模块，为空表示有效'' AFTER `deploy_task_id`',
    'SELECT 1');
PREPARE opsflow_v10_stmt FROM @opsflow_v10_ddl;
EXECUTE opsflow_v10_stmt;
DEALLOCATE PREPARE opsflow_v10_stmt;
