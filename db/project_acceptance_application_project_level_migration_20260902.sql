-- MAT-062: project-level acceptance applications no longer bind to a process task.
-- Existing non-null process_task_id values are retained for historical records.

SET NAMES utf8mb4;

DROP PROCEDURE IF EXISTS `project_acceptance_application_project_level_migration_20260902`;
DELIMITER $$

CREATE PROCEDURE `project_acceptance_application_project_level_migration_20260902`()
BEGIN
  DECLARE v_column_count BIGINT DEFAULT 0;
  DECLARE v_nullable_count BIGINT DEFAULT 0;

  SELECT COUNT(*) INTO v_column_count
  FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_acceptance_application'
    AND `COLUMN_NAME` = 'process_task_id';

  IF v_column_count <> 1 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'ACCEPTANCE_APPLICATION_PROCESS_TASK_COLUMN_MISSING';
  END IF;

  SELECT COUNT(*) INTO v_nullable_count
  FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_acceptance_application'
    AND `COLUMN_NAME` = 'process_task_id'
    AND `DATA_TYPE` = 'bigint'
    AND `IS_NULLABLE` = 'YES';

  IF v_nullable_count = 0 THEN
    ALTER TABLE `project_acceptance_application`
      MODIFY COLUMN `process_task_id` BIGINT NULL COMMENT '历史工序 ID（新申请不再绑定）';
  END IF;
END$$

DELIMITER ;
CALL `project_acceptance_application_project_level_migration_20260902`();
DROP PROCEDURE IF EXISTS `project_acceptance_application_project_level_migration_20260902`;
