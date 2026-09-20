-- Tenant-scoped Qwen connection configuration.
USE `ruoyi-vue-pro`;

SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS project_ai_qwen_credential (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT 'ID',
  tenant_id BIGINT NOT NULL DEFAULT 0 COMMENT '租户编号',
  api_key VARCHAR(2048) NULL COMMENT 'Qwen API Key',
  api_host VARCHAR(512) NULL COMMENT '百炼 OpenAI 兼容 API Host',
  chat_model VARCHAR(128) NULL COMMENT 'Qwen chat model',
  embedding_model VARCHAR(128) NULL COMMENT 'Qwen embedding model',
  creator VARCHAR(64) NULL COMMENT '创建者',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater VARCHAR(64) NULL COMMENT '更新者',
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted BIT(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  PRIMARY KEY (id),
  UNIQUE KEY uk_project_ai_qwen_credential_tenant (tenant_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='租户级 Qwen 连接配置';

SET @qwen_credential_api_key_ddl = 'SELECT 1';
SELECT IF(
  COUNT(*) = 0,
  'ALTER TABLE `project_ai_qwen_credential` ADD COLUMN `api_key` VARCHAR(2048) NULL COMMENT ''Qwen API Key'' AFTER `tenant_id`',
  'SELECT 1'
)
INTO @qwen_credential_api_key_ddl
FROM information_schema.columns
WHERE table_schema = DATABASE()
  AND table_name = 'project_ai_qwen_credential'
  AND column_name = 'api_key';
PREPARE qwen_credential_api_key_stmt FROM @qwen_credential_api_key_ddl;
EXECUTE qwen_credential_api_key_stmt;
DEALLOCATE PREPARE qwen_credential_api_key_stmt;

-- Existing installations may still have required legacy encryption columns.
-- They are no longer read or written, so make them nullable before saving the direct API key.
SET @qwen_credential_legacy_columns_ddl = 'SELECT 1';
SELECT IF(
  COUNT(*) = 4,
  'ALTER TABLE `project_ai_qwen_credential` MODIFY COLUMN `ciphertext` VARBINARY(4096) NULL, MODIFY COLUMN `nonce` VARBINARY(12) NULL, MODIFY COLUMN `key_version` VARCHAR(64) NULL, MODIFY COLUMN `fingerprint` CHAR(64) NULL',
  'SELECT 1'
)
INTO @qwen_credential_legacy_columns_ddl
FROM information_schema.columns
WHERE table_schema = DATABASE()
  AND table_name = 'project_ai_qwen_credential'
  AND column_name IN ('ciphertext', 'nonce', 'key_version', 'fingerprint');
PREPARE qwen_credential_legacy_columns_stmt FROM @qwen_credential_legacy_columns_ddl;
EXECUTE qwen_credential_legacy_columns_stmt;
DEALLOCATE PREPARE qwen_credential_legacy_columns_stmt;

SET @qwen_credential_api_host_ddl = 'SELECT 1';
SELECT IF(
  COUNT(*) = 0,
  'ALTER TABLE `project_ai_qwen_credential` ADD COLUMN `api_host` VARCHAR(512) NULL COMMENT ''百炼 OpenAI 兼容 API Host'' AFTER `api_key`',
  'SELECT 1'
)
INTO @qwen_credential_api_host_ddl
FROM information_schema.columns
WHERE table_schema = DATABASE()
  AND table_name = 'project_ai_qwen_credential'
  AND column_name = 'api_host';
PREPARE qwen_credential_api_host_stmt FROM @qwen_credential_api_host_ddl;
EXECUTE qwen_credential_api_host_stmt;
DEALLOCATE PREPARE qwen_credential_api_host_stmt;

-- MAT-017: preserve existing defaults until a tenant explicitly saves models.
SELECT IF(COUNT(*) = 0,
  'ALTER TABLE project_ai_qwen_credential ADD COLUMN chat_model VARCHAR(128) NULL', 'SELECT 1')
INTO @qwen_chat_model_ddl FROM information_schema.columns
WHERE table_schema = DATABASE() AND table_name = 'project_ai_qwen_credential' AND column_name = 'chat_model';
PREPARE qwen_chat_model_stmt FROM @qwen_chat_model_ddl;
EXECUTE qwen_chat_model_stmt;
DEALLOCATE PREPARE qwen_chat_model_stmt;

SELECT IF(COUNT(*) = 0,
  'ALTER TABLE project_ai_qwen_credential ADD COLUMN embedding_model VARCHAR(128) NULL', 'SELECT 1')
INTO @qwen_embedding_model_ddl FROM information_schema.columns
WHERE table_schema = DATABASE() AND table_name = 'project_ai_qwen_credential' AND column_name = 'embedding_model';
PREPARE qwen_embedding_model_stmt FROM @qwen_embedding_model_ddl;
EXECUTE qwen_embedding_model_stmt;
DEALLOCATE PREPARE qwen_embedding_model_stmt;

-- Keep the tenant uniqueness repair conditional so an existing table/data is untouched.
SET @qwen_credential_index_ddl = 'SELECT 1';
SELECT IF(
  COUNT(*) = 0,
  'ALTER TABLE `project_ai_qwen_credential` ADD UNIQUE KEY `uk_project_ai_qwen_credential_tenant` (`tenant_id`)',
  'SELECT 1'
)
INTO @qwen_credential_index_ddl
FROM information_schema.statistics
WHERE table_schema = DATABASE()
  AND table_name = 'project_ai_qwen_credential'
  AND index_name = 'uk_project_ai_qwen_credential_tenant';
PREPARE qwen_credential_index_stmt FROM @qwen_credential_index_ddl;
EXECUTE qwen_credential_index_stmt;
DEALLOCATE PREPARE qwen_credential_index_stmt;
