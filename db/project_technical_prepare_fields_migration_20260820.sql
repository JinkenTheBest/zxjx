-- Technical-preparation field compatibility upgrade (2026-08-20).
-- Adds only the fields required by MAT-004-A and is safe to rerun.

SET NAMES utf8mb4;

DROP PROCEDURE IF EXISTS `project_technical_prepare_fields_migration_20260820`;
DELIMITER $$

CREATE PROCEDURE `project_technical_prepare_fields_migration_20260820`()
BEGIN
  DECLARE v_table_count BIGINT DEFAULT 0;
  DECLARE v_column_count BIGINT DEFAULT 0;
  DECLARE v_invalid_count BIGINT DEFAULT 0;

  SELECT COUNT(*) INTO v_table_count
  FROM `information_schema`.`TABLES`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_technical_prepare'
    AND `TABLE_TYPE` = 'BASE TABLE';
  IF v_table_count <> 1 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'TECHNICAL_PREPARE_FIELDS_TABLE_MISSING: project_technical_prepare';
  END IF;

  SELECT COUNT(*) INTO v_column_count
  FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_technical_prepare'
    AND `COLUMN_NAME` = 'technical_owner_user_id';
  IF v_column_count = 0 THEN
    ALTER TABLE `project_technical_prepare`
      ADD COLUMN `technical_owner_user_id` BIGINT NULL COMMENT '技术负责人' AFTER `project_id`;
  ELSE
    SELECT COUNT(*) INTO v_invalid_count
    FROM `information_schema`.`COLUMNS`
    WHERE `TABLE_SCHEMA` = DATABASE()
      AND `TABLE_NAME` = 'project_technical_prepare'
      AND `COLUMN_NAME` = 'technical_owner_user_id'
      AND `COLUMN_TYPE` = 'bigint'
      AND `IS_NULLABLE` = 'YES'
      AND `COLUMN_DEFAULT` IS NULL
      AND `EXTRA` = '';
    IF v_invalid_count <> 1 THEN
      SIGNAL SQLSTATE '45000'
        SET MESSAGE_TEXT = 'TECHNICAL_PREPARE_FIELDS_COLUMN_SHAPE_INVALID: technical_owner_user_id';
    END IF;
  END IF;

  SELECT COUNT(*) INTO v_column_count
  FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_technical_prepare'
    AND `COLUMN_NAME` = 'drawing_description';
  IF v_column_count = 0 THEN
    ALTER TABLE `project_technical_prepare`
      ADD COLUMN `drawing_description` VARCHAR(1000) NULL COMMENT '图纸说明' AFTER `drawing_url`;
  ELSE
    SELECT COUNT(*) INTO v_invalid_count
    FROM `information_schema`.`COLUMNS`
    WHERE `TABLE_SCHEMA` = DATABASE()
      AND `TABLE_NAME` = 'project_technical_prepare'
      AND `COLUMN_NAME` = 'drawing_description'
      AND `COLUMN_TYPE` = 'varchar(1000)'
      AND `IS_NULLABLE` = 'YES'
      AND `COLUMN_DEFAULT` IS NULL
      AND `EXTRA` = '';
    IF v_invalid_count <> 1 THEN
      SIGNAL SQLSTATE '45000'
        SET MESSAGE_TEXT = 'TECHNICAL_PREPARE_FIELDS_COLUMN_SHAPE_INVALID: drawing_description';
    END IF;
  END IF;

  SELECT COUNT(*) INTO v_column_count
  FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_technical_prepare'
    AND `COLUMN_NAME` = 'return_reason';
  IF v_column_count = 0 THEN
    ALTER TABLE `project_technical_prepare`
      ADD COLUMN `return_reason` VARCHAR(500) NULL COMMENT '退回原因' AFTER `confirm_time`;
  ELSE
    SELECT COUNT(*) INTO v_invalid_count
    FROM `information_schema`.`COLUMNS`
    WHERE `TABLE_SCHEMA` = DATABASE()
      AND `TABLE_NAME` = 'project_technical_prepare'
      AND `COLUMN_NAME` = 'return_reason'
      AND `COLUMN_TYPE` = 'varchar(500)'
      AND `IS_NULLABLE` = 'YES'
      AND `COLUMN_DEFAULT` IS NULL
      AND `EXTRA` = '';
    IF v_invalid_count <> 1 THEN
      SIGNAL SQLSTATE '45000'
        SET MESSAGE_TEXT = 'TECHNICAL_PREPARE_FIELDS_COLUMN_SHAPE_INVALID: return_reason';
    END IF;
  END IF;

  SELECT COUNT(*) INTO v_column_count
  FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_technical_prepare'
    AND `COLUMN_NAME` = 'process_requirement';
  IF v_column_count = 0 THEN
    ALTER TABLE `project_technical_prepare`
      ADD COLUMN `process_requirement` TEXT NULL COMMENT '工艺要求' AFTER `drawing_description`;
  ELSE
    SELECT COUNT(*) INTO v_invalid_count
    FROM `information_schema`.`COLUMNS`
    WHERE `TABLE_SCHEMA` = DATABASE()
      AND `TABLE_NAME` = 'project_technical_prepare'
      AND `COLUMN_NAME` = 'process_requirement'
      AND `DATA_TYPE` = 'text'
      AND `IS_NULLABLE` = 'YES';
    IF v_invalid_count <> 1 THEN
      ALTER TABLE `project_technical_prepare`
        MODIFY COLUMN `process_requirement` TEXT NULL COMMENT '工艺要求';
    END IF;
  END IF;

  SELECT COUNT(*) INTO v_column_count
  FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_technical_prepare'
    AND `COLUMN_NAME` = 'technical_requirement';
  IF v_column_count = 0 THEN
    ALTER TABLE `project_technical_prepare`
      ADD COLUMN `technical_requirement` TEXT NULL COMMENT '技术要求' AFTER `process_requirement`;
  ELSE
    SELECT COUNT(*) INTO v_invalid_count
    FROM `information_schema`.`COLUMNS`
    WHERE `TABLE_SCHEMA` = DATABASE()
      AND `TABLE_NAME` = 'project_technical_prepare'
      AND `COLUMN_NAME` = 'technical_requirement'
      AND `DATA_TYPE` = 'text'
      AND `IS_NULLABLE` = 'YES';
    IF v_invalid_count <> 1 THEN
      ALTER TABLE `project_technical_prepare`
        MODIFY COLUMN `technical_requirement` TEXT NULL COMMENT '技术要求';
    END IF;
  END IF;

  SELECT COUNT(*) INTO v_column_count
  FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_technical_prepare'
    AND `COLUMN_NAME` = 'safety_requirement';
  IF v_column_count = 0 THEN
    ALTER TABLE `project_technical_prepare`
      ADD COLUMN `safety_requirement` TEXT NULL COMMENT '安全要求' AFTER `technical_requirement`;
  ELSE
    SELECT COUNT(*) INTO v_invalid_count
    FROM `information_schema`.`COLUMNS`
    WHERE `TABLE_SCHEMA` = DATABASE()
      AND `TABLE_NAME` = 'project_technical_prepare'
      AND `COLUMN_NAME` = 'safety_requirement'
      AND `DATA_TYPE` = 'text'
      AND `IS_NULLABLE` = 'YES';
    IF v_invalid_count <> 1 THEN
      ALTER TABLE `project_technical_prepare`
        MODIFY COLUMN `safety_requirement` TEXT NULL COMMENT '安全要求';
    END IF;
  END IF;
  -- NULL preserves legacy drawing_url; [] explicitly means all drawings were removed.
  SELECT COUNT(*) INTO v_column_count
  FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_technical_prepare'
    AND `COLUMN_NAME` = 'drawing_files';
  IF v_column_count = 0 THEN
    ALTER TABLE `project_technical_prepare`
      ADD COLUMN `drawing_files` JSON NULL COMMENT '图纸文件列表（文件名及地址）' AFTER `drawing_url`;
  ELSE
    SELECT COUNT(*) INTO v_invalid_count
    FROM `information_schema`.`COLUMNS`
    WHERE `TABLE_SCHEMA` = DATABASE()
      AND `TABLE_NAME` = 'project_technical_prepare'
      AND `COLUMN_NAME` = 'drawing_files'
      AND `DATA_TYPE` = 'json'
      AND `IS_NULLABLE` = 'YES';
    IF v_invalid_count <> 1 THEN
      SIGNAL SQLSTATE '45000'
        SET MESSAGE_TEXT = 'TECHNICAL_PREPARE_FIELDS_COLUMN_SHAPE_INVALID: drawing_files';
    END IF;
  END IF;
END$$

DELIMITER ;
CALL `project_technical_prepare_fields_migration_20260820`();
DROP PROCEDURE IF EXISTS `project_technical_prepare_fields_migration_20260820`;
