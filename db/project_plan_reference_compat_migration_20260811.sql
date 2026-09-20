-- Project plan-reference compatibility upgrade (2026-08-11).
-- Adds the nullable plan_approval_id reference required by the current
-- project cost/material contracts without changing existing business rows.
-- Safe to run repeatedly; incompatible existing columns fail explicitly.

SET NAMES utf8mb4;
SET @project_plan_reference_migration_error = NULL;

DROP PROCEDURE IF EXISTS `project_plan_reference_compat_migration_20260811`;
DELIMITER $$

CREATE PROCEDURE `project_plan_reference_compat_migration_20260811`()
BEGIN
  DECLARE v_lock_acquired INT DEFAULT 0;
  DECLARE v_lock_release INT DEFAULT 0;
  DECLARE v_table_count BIGINT DEFAULT 0;
  DECLARE v_column_count BIGINT DEFAULT 0;
  DECLARE v_error_message TEXT DEFAULT NULL;

  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    GET DIAGNOSTICS CONDITION 1 v_error_message = MESSAGE_TEXT;
    SET @project_plan_reference_migration_error = LEFT(v_error_message, 64);
    IF v_lock_acquired = 1 THEN
      SELECT RELEASE_LOCK('project_plan_reference_compat_migration_20260811') INTO v_lock_release;
    END IF;
  END;

  SELECT GET_LOCK('project_plan_reference_compat_migration_20260811', 0) INTO v_lock_acquired;
  IF COALESCE(v_lock_acquired, 0) <> 1 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'plan_reference_migration_lock_unavailable';
  END IF;

  SELECT COUNT(*) INTO v_table_count
  FROM `information_schema`.`TABLES`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` IN ('project_cost_apply', 'project_material_requisition')
    AND `TABLE_TYPE` = 'BASE TABLE'
    AND `ENGINE` = 'InnoDB';
  IF v_table_count <> 2 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'plan_reference_base_tables_missing_or_invalid';
  END IF;

  SELECT COUNT(*) INTO v_column_count
  FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` IN ('project_cost_apply', 'project_material_requisition')
    AND `COLUMN_NAME` = 'plan_approval_id'
    AND NOT (`COLUMN_TYPE` = 'bigint' AND `IS_NULLABLE` = 'YES'
             AND `COLUMN_DEFAULT` IS NULL AND `EXTRA` = '');
  IF v_column_count > 0 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'plan_reference_column_shape_invalid';
  END IF;

  SELECT COUNT(*) INTO v_column_count
  FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` IN ('project_cost_apply', 'project_material_requisition')
    AND `COLUMN_NAME` = 'plan_approval_id';
  IF v_column_count < 2 THEN
    IF NOT EXISTS (
      SELECT 1 FROM `information_schema`.`COLUMNS`
      WHERE `TABLE_SCHEMA` = DATABASE()
        AND `TABLE_NAME` = 'project_cost_apply'
        AND `COLUMN_NAME` = 'plan_approval_id'
    ) THEN
      ALTER TABLE `project_cost_apply`
        ADD COLUMN `plan_approval_id` BIGINT NULL COMMENT '计划审批单 ID'
        AFTER `project_id`;
    END IF;
    IF NOT EXISTS (
      SELECT 1 FROM `information_schema`.`COLUMNS`
      WHERE `TABLE_SCHEMA` = DATABASE()
        AND `TABLE_NAME` = 'project_material_requisition'
        AND `COLUMN_NAME` = 'plan_approval_id'
    ) THEN
      ALTER TABLE `project_material_requisition`
        ADD COLUMN `plan_approval_id` BIGINT NULL COMMENT '计划审批单 ID'
        AFTER `project_id`;
    END IF;
  END IF;

  SELECT COUNT(*) INTO v_column_count
  FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` IN ('project_cost_apply', 'project_material_requisition')
    AND `COLUMN_NAME` = 'plan_approval_id'
    AND `COLUMN_TYPE` = 'bigint'
    AND `IS_NULLABLE` = 'YES'
    AND `COLUMN_DEFAULT` IS NULL
    AND `EXTRA` = '';
  IF v_column_count <> 2 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'plan_reference_columns_not_applied';
  END IF;

  SELECT RELEASE_LOCK('project_plan_reference_compat_migration_20260811') INTO v_lock_release;
  SET v_lock_acquired = 0;
  IF COALESCE(v_lock_release, 0) <> 1 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'plan_reference_migration_lock_release_failed';
  END IF;
END$$

DELIMITER ;
CALL `project_plan_reference_compat_migration_20260811`();
DROP PROCEDURE IF EXISTS `project_plan_reference_compat_migration_20260811`;
SET @project_plan_reference_migration_failure_sql = IF(
  @project_plan_reference_migration_error IS NULL,
  'DO 0',
  CONCAT('SELECT 1 FROM `', REPLACE(@project_plan_reference_migration_error, '`', '``'), '`')
);
PREPARE project_plan_reference_migration_failure FROM @project_plan_reference_migration_failure_sql;
EXECUTE project_plan_reference_migration_failure;
DEALLOCATE PREPARE project_plan_reference_migration_failure;
