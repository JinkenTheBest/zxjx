-- Work-report create idempotency (2026-07-30).
-- This upgrades an existing schema. Fresh-install schema changes are intentionally handled separately.

SET NAMES utf8mb4;

DROP PROCEDURE IF EXISTS `project_work_report_idempotency_20260730`;
DELIMITER $$

CREATE PROCEDURE `project_work_report_idempotency_20260730`()
BEGIN
  DECLARE v_table_count BIGINT DEFAULT 0;
  DECLARE v_column_count BIGINT DEFAULT 0;
  DECLARE v_data_type VARCHAR(64) DEFAULT NULL;
  DECLARE v_column_type VARCHAR(255) DEFAULT NULL;
  DECLARE v_nullable VARCHAR(3) DEFAULT NULL;
  DECLARE v_max_length BIGINT DEFAULT NULL;
  DECLARE v_index_part_count BIGINT DEFAULT 0;
  DECLARE v_index_columns VARCHAR(255) DEFAULT NULL;
  DECLARE v_index_non_unique INT DEFAULT NULL;
  DECLARE v_stmt_prepared BOOLEAN DEFAULT FALSE;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    IF v_stmt_prepared THEN
      DEALLOCATE PREPARE work_report_idempotency_stmt;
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
      SET MESSAGE_TEXT = 'WORK_REPORT_IDEMPOTENCY_TABLE_MISSING: project_work_report';
  END IF;

  SELECT COUNT(*), MIN(`DATA_TYPE`), MIN(`COLUMN_TYPE`), MIN(`IS_NULLABLE`),
         MIN(`CHARACTER_MAXIMUM_LENGTH`)
    INTO v_column_count, v_data_type, v_column_type, v_nullable, v_max_length
  FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_work_report'
    AND `COLUMN_NAME` = 'request_id';
  IF v_column_count = 0 THEN
    SET @work_report_idempotency_ddl =
      'ALTER TABLE `project_work_report` ADD COLUMN `request_id` VARCHAR(100) NULL COMMENT ''Idempotency request ID'' AFTER `id`';
    PREPARE work_report_idempotency_stmt FROM @work_report_idempotency_ddl;
    SET v_stmt_prepared = TRUE;
    EXECUTE work_report_idempotency_stmt;
    DEALLOCATE PREPARE work_report_idempotency_stmt;
    SET v_stmt_prepared = FALSE;
  ELSEIF v_column_count <> 1 OR v_data_type <> 'varchar' OR v_column_type <> 'varchar(100)'
      OR v_nullable <> 'YES' OR v_max_length <> 100 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'WORK_REPORT_IDEMPOTENCY_COLUMN_SHAPE_INVALID: request_id';
  END IF;

  SET @work_report_duplicate_count = 0;
  SET @work_report_idempotency_duplicate_sql =
    'SELECT COUNT(*) INTO @work_report_duplicate_count FROM (SELECT 1 FROM `project_work_report` WHERE `request_id` IS NOT NULL GROUP BY `tenant_id`, `request_id` HAVING COUNT(*) > 1) duplicate_keys';
  PREPARE work_report_idempotency_stmt FROM @work_report_idempotency_duplicate_sql;
  SET v_stmt_prepared = TRUE;
  EXECUTE work_report_idempotency_stmt;
  DEALLOCATE PREPARE work_report_idempotency_stmt;
  SET v_stmt_prepared = FALSE;
  IF @work_report_duplicate_count > 0 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'WORK_REPORT_IDEMPOTENCY_DUPLICATE_DATA: tenant_id/request_id';
  END IF;

  SELECT COUNT(*),
         GROUP_CONCAT(`COLUMN_NAME` ORDER BY `SEQ_IN_INDEX` SEPARATOR ','),
         MIN(`NON_UNIQUE`)
    INTO v_index_part_count, v_index_columns, v_index_non_unique
  FROM `information_schema`.`STATISTICS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_work_report'
    AND `INDEX_NAME` = 'uk_work_report_request_id';
  IF v_index_part_count = 0 THEN
    SET @work_report_idempotency_ddl =
      'ALTER TABLE `project_work_report` ADD UNIQUE KEY `uk_work_report_request_id` (`tenant_id`,`request_id`)';
    PREPARE work_report_idempotency_stmt FROM @work_report_idempotency_ddl;
    SET v_stmt_prepared = TRUE;
    EXECUTE work_report_idempotency_stmt;
    DEALLOCATE PREPARE work_report_idempotency_stmt;
    SET v_stmt_prepared = FALSE;
  ELSEIF v_index_part_count <> 2 OR v_index_columns <> 'tenant_id,request_id'
      OR v_index_non_unique <> 0 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'WORK_REPORT_IDEMPOTENCY_INDEX_SHAPE_INVALID: uk_work_report_request_id';
  END IF;

  SET v_index_part_count = 0;
  SET v_index_columns = NULL;
  SET v_index_non_unique = NULL;
  SELECT COUNT(*),
         GROUP_CONCAT(`COLUMN_NAME` ORDER BY `SEQ_IN_INDEX` SEPARATOR ','),
         MIN(`NON_UNIQUE`)
    INTO v_index_part_count, v_index_columns, v_index_non_unique
  FROM `information_schema`.`STATISTICS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_work_report'
    AND `INDEX_NAME` = 'uk_work_report_request_id';
  IF v_index_part_count <> 2 OR v_index_columns <> 'tenant_id,request_id'
      OR v_index_non_unique <> 0 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'WORK_REPORT_IDEMPOTENCY_CREATE_FAILED: uk_work_report_request_id';
  END IF;
END$$

DELIMITER ;
CALL `project_work_report_idempotency_20260730`();
DROP PROCEDURE IF EXISTS `project_work_report_idempotency_20260730`;
