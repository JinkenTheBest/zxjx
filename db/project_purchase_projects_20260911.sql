-- MAT-178：先执行 project_purchase_migration_20260911.sql，再执行本文件。
-- 仅增量字段；旧计划行保留空值，入库读取时沿用旧计划主项目。
SET @purchase_project_ddl = IF(
  EXISTS(SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
    AND TABLE_NAME='project_plan_purchase_item' AND COLUMN_NAME='project_id'),
  'SELECT ''project_plan_purchase_item.project_id already exists'' AS migration_status',
  'ALTER TABLE project_plan_purchase_item ADD COLUMN project_id bigint DEFAULT NULL AFTER material_id');
PREPARE purchase_project_statement FROM @purchase_project_ddl;
EXECUTE purchase_project_statement;
DEALLOCATE PREPARE purchase_project_statement;
ALTER TABLE project_plan_approval MODIFY COLUMN project_id bigint DEFAULT NULL COMMENT '项目 ID';
