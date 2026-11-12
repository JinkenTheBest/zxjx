-- PH2-092：新增维修工费归属字段。先备份并明确选择数据库；禁止 --force。
-- 只增加可空字段，历史记录不回填；应用对新记录必填校验。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS project_repair_labor_owner_20261109;
DELIMITER $$
CREATE PROCEDURE project_repair_labor_owner_20261109()
BEGIN
  IF DATABASE() IS NULL OR NOT EXISTS (SELECT 1 FROM information_schema.TABLES
      WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'project_repair_labor' AND TABLE_TYPE = 'BASE TABLE') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '维修工费归属迁移失败：未选择数据库或工费表不存在';
  END IF;
  IF EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_repair_labor' AND COLUMN_NAME IN ('owner_dept_id', 'owner_user_id')
      AND (DATA_TYPE <> 'bigint' OR COLUMN_TYPE LIKE '%unsigned%' OR IS_NULLABLE <> 'YES' OR COLUMN_DEFAULT IS NOT NULL OR EXTRA <> '')) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '维修工费归属迁移失败：已有归属字段结构不符合要求';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_repair_labor' AND COLUMN_NAME = 'owner_dept_id') THEN
    ALTER TABLE project_repair_labor ADD COLUMN owner_dept_id BIGINT NULL COMMENT '工费责任部门';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_repair_labor' AND COLUMN_NAME = 'owner_user_id') THEN
    ALTER TABLE project_repair_labor ADD COLUMN owner_user_id BIGINT NULL COMMENT '工费负责人';
  END IF;
END$$
DELIMITER ;
CALL project_repair_labor_owner_20261109();
DROP PROCEDURE project_repair_labor_owner_20261109;
