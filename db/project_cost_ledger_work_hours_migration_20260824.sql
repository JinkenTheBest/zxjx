-- Cost-ledger labor hours compatibility upgrade (2026-08-24).
-- Monetary amount remains unchanged; existing rows receive NULL work_hours.

SET NAMES utf8mb4;

DROP PROCEDURE IF EXISTS `project_cost_ledger_work_hours_20260824`;
DELIMITER $$

CREATE PROCEDURE `project_cost_ledger_work_hours_20260824`()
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
      DEALLOCATE PREPARE cost_ledger_work_hours_stmt;
    END IF;
    RESIGNAL;
  END;

  SELECT COUNT(*) INTO v_table_count
  FROM `information_schema`.`TABLES`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_cost_ledger'
    AND `TABLE_TYPE` = 'BASE TABLE';
  IF v_table_count <> 1 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'COST_LEDGER_WORK_HOURS_TABLE_MISSING: project_cost_ledger';
  END IF;

  SELECT COUNT(*), MIN(`DATA_TYPE`), MIN(`COLUMN_TYPE`), MIN(`IS_NULLABLE`)
    INTO v_column_count, v_data_type, v_column_type, v_nullable
  FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_cost_ledger'
    AND `COLUMN_NAME` = 'work_hours';
  IF v_column_count = 0 THEN
    SET @cost_ledger_work_hours_ddl =
      'ALTER TABLE `project_cost_ledger` ADD COLUMN `work_hours` DECIMAL(18,4) NULL COMMENT ''人工工时数量'' AFTER `amount`';
    PREPARE cost_ledger_work_hours_stmt FROM @cost_ledger_work_hours_ddl;
    SET v_stmt_prepared = TRUE;
    EXECUTE cost_ledger_work_hours_stmt;
    DEALLOCATE PREPARE cost_ledger_work_hours_stmt;
    SET v_stmt_prepared = FALSE;
  ELSEIF v_column_count <> 1 OR v_data_type <> 'decimal'
      OR v_column_type <> 'decimal(18,4)' OR v_nullable <> 'YES' THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'COST_LEDGER_WORK_HOURS_COLUMN_SHAPE_INVALID: work_hours';
  END IF;
END$$

DELIMITER ;
CALL `project_cost_ledger_work_hours_20260824`();
DROP PROCEDURE IF EXISTS `project_cost_ledger_work_hours_20260824`;
