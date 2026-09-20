-- MAT-016-A: tenant/data-scope keyed AI snapshot lifecycle columns and idempotency key.
USE `ruoyi-vue-pro`;

SET NAMES utf8mb4;

SET @ddl = 'SELECT 1';
SELECT IF(COUNT(*) > 0,
          'ALTER TABLE `project_ai_analysis_task` DROP INDEX `uk_ai_snapshot_scope_date_trigger`',
          'SELECT 1')
INTO @ddl
FROM information_schema.statistics
WHERE table_schema = DATABASE() AND table_name = 'project_ai_analysis_task'
  AND index_name = 'uk_ai_snapshot_scope_date_trigger';
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = 'SELECT 1';
SELECT IF(COUNT(*) = 0,
          'ALTER TABLE `project_ai_analysis_task` ADD COLUMN `scope_key` VARCHAR(96) NULL COMMENT ''租户与数据权限范围指纹'' AFTER `trigger_type`',
          'SELECT 1')
INTO @ddl
FROM information_schema.columns
WHERE table_schema = DATABASE() AND table_name = 'project_ai_analysis_task' AND column_name = 'scope_key';
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = 'SELECT 1';
SELECT IF(COUNT(*) > 0,
          'ALTER TABLE `project_ai_analysis_task` DROP INDEX `uk_ai_snapshot_scope_date`',
          'SELECT 1')
INTO @ddl
FROM information_schema.statistics
WHERE table_schema = DATABASE() AND table_name = 'project_ai_analysis_task'
  AND index_name = 'uk_ai_snapshot_scope_date';
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = 'SELECT 1';
SELECT IF(COUNT(*) = 0,
          'ALTER TABLE `project_ai_analysis_task` ADD COLUMN `scope_user_id` BIGINT NULL COMMENT ''数据权限范围代表用户'' AFTER `scope_key`',
          'SELECT 1')
INTO @ddl
FROM information_schema.columns
WHERE table_schema = DATABASE() AND table_name = 'project_ai_analysis_task' AND column_name = 'scope_user_id';
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = 'SELECT 1';
SELECT IF(COUNT(*) = 0,
          'ALTER TABLE `project_ai_analysis_task` ADD COLUMN `snapshot_date` DATE NULL COMMENT ''快照业务日期'' AFTER `scope_user_id`',
          'SELECT 1')
INTO @ddl
FROM information_schema.columns
WHERE table_schema = DATABASE() AND table_name = 'project_ai_analysis_task' AND column_name = 'snapshot_date';
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = 'SELECT 1';
SELECT IF(COUNT(*) = 0,
          'ALTER TABLE `project_ai_analysis_task` ADD COLUMN `snapshot_version` BIGINT NOT NULL DEFAULT 1 COMMENT ''快照运行版本'' AFTER `snapshot_date`',
          'SELECT 1')
INTO @ddl
FROM information_schema.columns
WHERE table_schema = DATABASE() AND table_name = 'project_ai_analysis_task' AND column_name = 'snapshot_version';
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = 'SELECT 1';
SELECT IF(COUNT(*) = 0,
          'ALTER TABLE `project_ai_analysis_task` ADD COLUMN `execution_token` VARCHAR(64) NULL COMMENT ''快照执行令牌'' AFTER `snapshot_version`',
          'SELECT 1')
INTO @ddl
FROM information_schema.columns
WHERE table_schema = DATABASE() AND table_name = 'project_ai_analysis_task' AND column_name = 'execution_token';
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = 'SELECT 1';
SELECT IF(COUNT(*) = 0,
          'ALTER TABLE `project_ai_analysis_task` ADD UNIQUE KEY `uk_ai_snapshot_scope_date_version` (`tenant_id`, `scope_key`, `snapshot_date`, `snapshot_version`)',
          'SELECT 1')
INTO @ddl
FROM information_schema.statistics
WHERE table_schema = DATABASE() AND table_name = 'project_ai_analysis_task'
  AND index_name = 'uk_ai_snapshot_scope_date_version';
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
