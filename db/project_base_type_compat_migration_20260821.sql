-- Project type compatibility upgrade (2026-08-21).
-- Existing rows remain NULL; new writes are validated by the project service.

SET NAMES utf8mb4;

DROP PROCEDURE IF EXISTS `project_base_type_compat_migration_20260821`;
DELIMITER $$

CREATE PROCEDURE `project_base_type_compat_migration_20260821`()
BEGIN
  DECLARE v_table_count BIGINT DEFAULT 0;
  DECLARE v_column_count BIGINT DEFAULT 0;
  DECLARE v_valid_count BIGINT DEFAULT 0;

  SELECT COUNT(*) INTO v_table_count
  FROM `information_schema`.`TABLES`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_base'
    AND `TABLE_TYPE` = 'BASE TABLE';
  IF v_table_count <> 1 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'PROJECT_BASE_TYPE_TABLE_MISSING: project_base';
  END IF;

  SELECT COUNT(*) INTO v_column_count
  FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_base'
    AND `COLUMN_NAME` = 'project_type';
  IF v_column_count = 0 THEN
    ALTER TABLE `project_base`
      ADD COLUMN `project_type` VARCHAR(16) NULL COMMENT '项目类型：维修/制作' AFTER `project_name`;
  ELSE
    SELECT COUNT(*) INTO v_valid_count
    FROM `information_schema`.`COLUMNS`
    WHERE `TABLE_SCHEMA` = DATABASE()
      AND `TABLE_NAME` = 'project_base'
      AND `COLUMN_NAME` = 'project_type'
      AND `COLUMN_TYPE` = 'varchar(16)'
      AND `IS_NULLABLE` = 'YES'
      AND `COLUMN_DEFAULT` IS NULL
      AND `EXTRA` = '';
    IF v_valid_count <> 1 THEN
      SIGNAL SQLSTATE '45000'
        SET MESSAGE_TEXT = 'PROJECT_BASE_TYPE_COLUMN_SHAPE_INVALID: project_type';
    END IF;
  END IF;
END$$

DELIMITER ;
CALL `project_base_type_compat_migration_20260821`();
DROP PROCEDURE IF EXISTS `project_base_type_compat_migration_20260821`;
