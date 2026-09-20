-- Process-task planned date compatibility upgrade (2026-08-24).
-- Adds nullable planned dates required by MAT-005-B and is safe to rerun.

SET NAMES utf8mb4;

DROP PROCEDURE IF EXISTS `project_process_task_plan_dates_migration_20260824`;
DELIMITER $$

CREATE PROCEDURE `project_process_task_plan_dates_migration_20260824`()
BEGIN
  DECLARE v_table_count BIGINT DEFAULT 0;
  DECLARE v_column_count BIGINT DEFAULT 0;
  DECLARE v_invalid_count BIGINT DEFAULT 0;

  SELECT COUNT(*) INTO v_table_count
  FROM `information_schema`.`TABLES`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_process_task'
    AND `TABLE_TYPE` = 'BASE TABLE';
  IF v_table_count <> 1 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'PROCESS_TASK_PLAN_DATES_TABLE_MISSING: project_process_task';
  END IF;

  SELECT COUNT(*) INTO v_column_count
  FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_process_task'
    AND `COLUMN_NAME` = 'plan_start_date';
  IF v_column_count = 0 THEN
    ALTER TABLE `project_process_task`
      ADD COLUMN `plan_start_date` DATE NULL COMMENT '计划开始日期' AFTER `finish_time`;
  ELSE
    SELECT COUNT(*) INTO v_invalid_count
    FROM `information_schema`.`COLUMNS`
    WHERE `TABLE_SCHEMA` = DATABASE()
      AND `TABLE_NAME` = 'project_process_task'
      AND `COLUMN_NAME` = 'plan_start_date'
      AND `COLUMN_TYPE` = 'date'
      AND `IS_NULLABLE` = 'YES'
      AND `COLUMN_DEFAULT` IS NULL
      AND `EXTRA` = '';
    IF v_invalid_count <> 1 THEN
      SIGNAL SQLSTATE '45000'
        SET MESSAGE_TEXT = 'PROCESS_TASK_PLAN_DATES_COLUMN_SHAPE_INVALID: plan_start_date';
    END IF;
  END IF;

  SELECT COUNT(*) INTO v_column_count
  FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_process_task'
    AND `COLUMN_NAME` = 'plan_finish_date';
  IF v_column_count = 0 THEN
    ALTER TABLE `project_process_task`
      ADD COLUMN `plan_finish_date` DATE NULL COMMENT '计划完成日期' AFTER `plan_start_date`;
  ELSE
    SELECT COUNT(*) INTO v_invalid_count
    FROM `information_schema`.`COLUMNS`
    WHERE `TABLE_SCHEMA` = DATABASE()
      AND `TABLE_NAME` = 'project_process_task'
      AND `COLUMN_NAME` = 'plan_finish_date'
      AND `COLUMN_TYPE` = 'date'
      AND `IS_NULLABLE` = 'YES'
      AND `COLUMN_DEFAULT` IS NULL
      AND `EXTRA` = '';
    IF v_invalid_count <> 1 THEN
      SIGNAL SQLSTATE '45000'
        SET MESSAGE_TEXT = 'PROCESS_TASK_PLAN_DATES_COLUMN_SHAPE_INVALID: plan_finish_date';
    END IF;
  END IF;
END$$

DELIMITER ;
CALL `project_process_task_plan_dates_migration_20260824`();
DROP PROCEDURE IF EXISTS `project_process_task_plan_dates_migration_20260824`;
