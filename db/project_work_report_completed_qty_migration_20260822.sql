-- Work-report completed quantity compatibility upgrade (2026-08-22).
-- Existing rows remain NULL; incompatible schemas fail explicitly.

SET NAMES utf8mb4;

DROP PROCEDURE IF EXISTS `project_work_report_completed_qty_20260822`;
DELIMITER $$

CREATE PROCEDURE `project_work_report_completed_qty_20260822`()
BEGIN
  DECLARE v_table_count BIGINT DEFAULT 0;
  DECLARE v_column_count BIGINT DEFAULT 0;
  DECLARE v_data_type VARCHAR(64) DEFAULT NULL;
  DECLARE v_column_type VARCHAR(255) DEFAULT NULL;
  DECLARE v_nullable VARCHAR(3) DEFAULT NULL;
  DECLARE v_stmt_prepared BOOLEAN DEFAULT FALSE;

  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    IF v_stmt_prepared THEN
      DEALLOCATE PREPARE work_report_completed_qty_stmt;
    END IF;
    RESIGNAL;
  END;

  SELECT COUNT(*) INTO v_table_count
  FROM `information_schema`.`TABLES`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_work_report'
    AND `TABLE_TYPE` = 'BASE TABLE';
  IF v_table_count <> 1 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'WORK_REPORT_COMPLETED_QTY_TABLE_MISSING: project_work_report';
  END IF;

  SELECT COUNT(*), MIN(`DATA_TYPE`), MIN(`COLUMN_TYPE`), MIN(`IS_NULLABLE`)
    INTO v_column_count, v_data_type, v_column_type, v_nullable
  FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_work_report'
    AND `COLUMN_NAME` = 'completed_qty';
  IF v_column_count = 0 THEN
    SET @work_report_completed_qty_ddl =
      'ALTER TABLE `project_work_report` ADD COLUMN `completed_qty` DECIMAL(18,4) NULL COMMENT ''完成数量'' AFTER `work_hours`';
    PREPARE work_report_completed_qty_stmt FROM @work_report_completed_qty_ddl;
    SET v_stmt_prepared = TRUE;
    EXECUTE work_report_completed_qty_stmt;
    DEALLOCATE PREPARE work_report_completed_qty_stmt;
    SET v_stmt_prepared = FALSE;
  ELSEIF v_column_count <> 1 OR v_data_type <> 'decimal'
      OR v_column_type <> 'decimal(18,4)' OR v_nullable <> 'YES' THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'WORK_REPORT_COMPLETED_QTY_COLUMN_SHAPE_INVALID: completed_qty';
  END IF;
END$$

DELIMITER ;
CALL `project_work_report_completed_qty_20260822`();
DROP PROCEDURE IF EXISTS `project_work_report_completed_qty_20260822`;
