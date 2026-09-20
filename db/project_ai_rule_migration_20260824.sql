-- Tenant-scoped AI rule versioning migration for MAT-015-C.
-- This migration only adds lifecycle metadata; it never calls an external model or reads secrets.
USE `ruoyi-vue-pro`;

SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS `project_ai_rule_def` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT 'ID',
  `rule_code` VARCHAR(64) NOT NULL COMMENT '规则编码',
  `rule_name` VARCHAR(100) NOT NULL COMMENT '规则名称',
  `biz_object` VARCHAR(64) NOT NULL COMMENT '业务对象',
  `analysis_type` VARCHAR(64) NOT NULL COMMENT '分析类型',
  `rule_type` VARCHAR(64) NOT NULL COMMENT '规则类型 threshold/statistics/llm/mixed',
  `rule_config` JSON NOT NULL COMMENT '规则配置',
  `prompt_template` TEXT NULL COMMENT '提示词模板',
  `enabled` TINYINT NOT NULL DEFAULT 1 COMMENT '是否启用',
  `sort_no` INT NOT NULL DEFAULT 0 COMMENT '排序',
  `version` BIGINT NOT NULL DEFAULT 1 COMMENT '乐观锁版本',
  `creator` VARCHAR(64) NULL COMMENT '创建者',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` VARCHAR(64) NULL COMMENT '更新者',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` BIT(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id` BIGINT NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ai_rule_code` (`rule_code`, `tenant_id`),
  KEY `idx_ai_rule_biz_analysis` (`biz_object`, `analysis_type`, `enabled`, `tenant_id`),
  KEY `idx_ai_rule_version` (`id`, `tenant_id`, `version`, `deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='项目 AI 规则定义';

SET @ai_rule_version_ddl = 'SELECT 1';
SELECT IF(
  COUNT(*) = 0,
  'ALTER TABLE `project_ai_rule_def` ADD COLUMN `version` BIGINT NOT NULL DEFAULT 1 COMMENT ''乐观锁版本'' AFTER `sort_no`',
  'SELECT 1'
)
INTO @ai_rule_version_ddl
FROM information_schema.columns
WHERE table_schema = DATABASE()
  AND table_name = 'project_ai_rule_def'
  AND column_name = 'version';
PREPARE ai_rule_version_stmt FROM @ai_rule_version_ddl;
EXECUTE ai_rule_version_stmt;
DEALLOCATE PREPARE ai_rule_version_stmt;

UPDATE `project_ai_rule_def`
SET `version` = 1
WHERE `version` IS NULL OR `version` < 1;

SET @ai_rule_version_index_ddl = 'SELECT 1';
SELECT IF(
  COUNT(*) = 0,
  'ALTER TABLE `project_ai_rule_def` ADD KEY `idx_ai_rule_version` (`id`, `tenant_id`, `version`, `deleted`)',
  'SELECT 1'
)
INTO @ai_rule_version_index_ddl
FROM information_schema.statistics
WHERE table_schema = DATABASE()
  AND table_name = 'project_ai_rule_def'
  AND index_name = 'idx_ai_rule_version';
PREPARE ai_rule_version_index_stmt FROM @ai_rule_version_index_ddl;
EXECUTE ai_rule_version_index_stmt;
DEALLOCATE PREPARE ai_rule_version_index_stmt;
