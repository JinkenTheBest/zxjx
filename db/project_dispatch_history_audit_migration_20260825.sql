-- Persist the immutable dispatch-history audit contract for MAT-005-C.
-- Safe to rerun against databases created before the audit columns existed.

SET NAMES utf8mb4;

DROP PROCEDURE IF EXISTS `project_dispatch_history_audit_migration_20260825`;
DELIMITER $$

CREATE PROCEDURE `project_dispatch_history_audit_migration_20260825`()
BEGIN
  DECLARE v_table_count BIGINT DEFAULT 0;
  DECLARE v_column_count BIGINT DEFAULT 0;
  DECLARE v_invalid_count BIGINT DEFAULT 0;

  SELECT COUNT(*) INTO v_table_count
  FROM `information_schema`.`TABLES`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_dispatch_history'
    AND `TABLE_TYPE` = 'BASE TABLE';
  IF v_table_count <> 1 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'DISPATCH_HISTORY_AUDIT_TABLE_MISSING: project_dispatch_history';
  END IF;

  SELECT COUNT(*) INTO v_column_count FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_dispatch_history'
    AND `COLUMN_NAME` = 'transfer_progress';
  IF v_column_count = 0 THEN
    ALTER TABLE `project_dispatch_history`
      ADD COLUMN `transfer_progress` DECIMAL(8,4) NULL COMMENT '转移时工序进度' AFTER `to_owner_user_id`;
  ELSE
    SELECT COUNT(*) INTO v_invalid_count FROM `information_schema`.`COLUMNS`
    WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_dispatch_history'
      AND `COLUMN_NAME` = 'transfer_progress' AND `COLUMN_TYPE` = 'decimal(8,4)'
      AND `IS_NULLABLE` = 'YES' AND `COLUMN_DEFAULT` IS NULL AND `EXTRA` = '';
    IF v_invalid_count <> 1 THEN
      SIGNAL SQLSTATE '45000'
        SET MESSAGE_TEXT = 'DISPATCH_HISTORY_AUDIT_COLUMN_SHAPE_INVALID: transfer_progress';
    END IF;
  END IF;

  SELECT COUNT(*) INTO v_column_count FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_dispatch_history'
    AND `COLUMN_NAME` = 'from_owner_dept_name';
  IF v_column_count = 0 THEN
    ALTER TABLE `project_dispatch_history`
      ADD COLUMN `from_owner_dept_name` VARCHAR(255) NULL COMMENT '原负责部门名称' AFTER `transfer_progress`;
  ELSE
    SELECT COUNT(*) INTO v_invalid_count FROM `information_schema`.`COLUMNS`
    WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_dispatch_history'
      AND `COLUMN_NAME` = 'from_owner_dept_name' AND `COLUMN_TYPE` = 'varchar(255)'
      AND `IS_NULLABLE` = 'YES' AND `COLUMN_DEFAULT` IS NULL AND `EXTRA` = '';
    IF v_invalid_count <> 1 THEN
      SIGNAL SQLSTATE '45000'
        SET MESSAGE_TEXT = 'DISPATCH_HISTORY_AUDIT_COLUMN_SHAPE_INVALID: from_owner_dept_name';
    END IF;
  END IF;

  SELECT COUNT(*) INTO v_column_count FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_dispatch_history'
    AND `COLUMN_NAME` = 'from_owner_user_name';
  IF v_column_count = 0 THEN
    ALTER TABLE `project_dispatch_history`
      ADD COLUMN `from_owner_user_name` VARCHAR(255) NULL COMMENT '原负责人名称' AFTER `from_owner_dept_name`;
  ELSE
    SELECT COUNT(*) INTO v_invalid_count FROM `information_schema`.`COLUMNS`
    WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_dispatch_history'
      AND `COLUMN_NAME` = 'from_owner_user_name' AND `COLUMN_TYPE` = 'varchar(255)'
      AND `IS_NULLABLE` = 'YES' AND `COLUMN_DEFAULT` IS NULL AND `EXTRA` = '';
    IF v_invalid_count <> 1 THEN
      SIGNAL SQLSTATE '45000'
        SET MESSAGE_TEXT = 'DISPATCH_HISTORY_AUDIT_COLUMN_SHAPE_INVALID: from_owner_user_name';
    END IF;
  END IF;

  SELECT COUNT(*) INTO v_column_count FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_dispatch_history'
    AND `COLUMN_NAME` = 'to_owner_dept_name';
  IF v_column_count = 0 THEN
    ALTER TABLE `project_dispatch_history`
      ADD COLUMN `to_owner_dept_name` VARCHAR(255) NULL COMMENT '新负责部门名称' AFTER `from_owner_user_name`;
  ELSE
    SELECT COUNT(*) INTO v_invalid_count FROM `information_schema`.`COLUMNS`
    WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_dispatch_history'
      AND `COLUMN_NAME` = 'to_owner_dept_name' AND `COLUMN_TYPE` = 'varchar(255)'
      AND `IS_NULLABLE` = 'YES' AND `COLUMN_DEFAULT` IS NULL AND `EXTRA` = '';
    IF v_invalid_count <> 1 THEN
      SIGNAL SQLSTATE '45000'
        SET MESSAGE_TEXT = 'DISPATCH_HISTORY_AUDIT_COLUMN_SHAPE_INVALID: to_owner_dept_name';
    END IF;
  END IF;

  SELECT COUNT(*) INTO v_column_count FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_dispatch_history'
    AND `COLUMN_NAME` = 'to_owner_user_name';
  IF v_column_count = 0 THEN
    ALTER TABLE `project_dispatch_history`
      ADD COLUMN `to_owner_user_name` VARCHAR(255) NULL COMMENT '新负责人名称' AFTER `to_owner_dept_name`;
  ELSE
    SELECT COUNT(*) INTO v_invalid_count FROM `information_schema`.`COLUMNS`
    WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_dispatch_history'
      AND `COLUMN_NAME` = 'to_owner_user_name' AND `COLUMN_TYPE` = 'varchar(255)'
      AND `IS_NULLABLE` = 'YES' AND `COLUMN_DEFAULT` IS NULL AND `EXTRA` = '';
    IF v_invalid_count <> 1 THEN
      SIGNAL SQLSTATE '45000'
        SET MESSAGE_TEXT = 'DISPATCH_HISTORY_AUDIT_COLUMN_SHAPE_INVALID: to_owner_user_name';
    END IF;
  END IF;

  SELECT COUNT(*) INTO v_column_count FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_dispatch_history'
    AND `COLUMN_NAME` = 'operator_user_name';
  IF v_column_count = 0 THEN
    ALTER TABLE `project_dispatch_history`
      ADD COLUMN `operator_user_name` VARCHAR(255) NULL COMMENT '操作人名称' AFTER `operator_user_id`;
  ELSE
    SELECT COUNT(*) INTO v_invalid_count FROM `information_schema`.`COLUMNS`
    WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_dispatch_history'
      AND `COLUMN_NAME` = 'operator_user_name' AND `COLUMN_TYPE` = 'varchar(255)'
      AND `IS_NULLABLE` = 'YES' AND `COLUMN_DEFAULT` IS NULL AND `EXTRA` = '';
    IF v_invalid_count <> 1 THEN
      SIGNAL SQLSTATE '45000'
        SET MESSAGE_TEXT = 'DISPATCH_HISTORY_AUDIT_COLUMN_SHAPE_INVALID: operator_user_name';
    END IF;
  END IF;

  SELECT COUNT(*) INTO v_column_count FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_dispatch_history'
    AND `COLUMN_NAME` = 'before_snapshot';
  IF v_column_count = 0 THEN
    ALTER TABLE `project_dispatch_history`
      ADD COLUMN `before_snapshot` JSON NULL COMMENT '变更前不可变快照' AFTER `custom_data`;
  ELSE
    SELECT COUNT(*) INTO v_invalid_count FROM `information_schema`.`COLUMNS`
    WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_dispatch_history'
      AND `COLUMN_NAME` = 'before_snapshot' AND `COLUMN_TYPE` = 'json'
      AND `IS_NULLABLE` = 'YES' AND `COLUMN_DEFAULT` IS NULL AND `EXTRA` = '';
    IF v_invalid_count <> 1 THEN
      SIGNAL SQLSTATE '45000'
        SET MESSAGE_TEXT = 'DISPATCH_HISTORY_AUDIT_COLUMN_SHAPE_INVALID: before_snapshot';
    END IF;
  END IF;

  SELECT COUNT(*) INTO v_column_count FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_dispatch_history'
    AND `COLUMN_NAME` = 'after_snapshot';
  IF v_column_count = 0 THEN
    ALTER TABLE `project_dispatch_history`
      ADD COLUMN `after_snapshot` JSON NULL COMMENT '变更后不可变快照' AFTER `before_snapshot`;
  ELSE
    SELECT COUNT(*) INTO v_invalid_count FROM `information_schema`.`COLUMNS`
    WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_dispatch_history'
      AND `COLUMN_NAME` = 'after_snapshot' AND `COLUMN_TYPE` = 'json'
      AND `IS_NULLABLE` = 'YES' AND `COLUMN_DEFAULT` IS NULL AND `EXTRA` = '';
    IF v_invalid_count <> 1 THEN
      SIGNAL SQLSTATE '45000'
        SET MESSAGE_TEXT = 'DISPATCH_HISTORY_AUDIT_COLUMN_SHAPE_INVALID: after_snapshot';
    END IF;
  END IF;
END$$

DELIMITER ;
CALL `project_dispatch_history_audit_migration_20260825`();
DROP PROCEDURE IF EXISTS `project_dispatch_history_audit_migration_20260825`;
