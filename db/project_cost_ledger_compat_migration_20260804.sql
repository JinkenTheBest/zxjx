-- Project cost ledger compatibility upgrade (2026-08-04).
-- Adds the fields already required by ProjectCostLedgerDO without inserting business data.
-- Safe to run repeatedly; incompatible existing columns or indexes fail explicitly.

SET NAMES utf8mb4;
SET @project_cost_ledger_migration_error = NULL;

DROP PROCEDURE IF EXISTS `project_cost_ledger_compat_migration_20260804`;
DELIMITER $$

CREATE PROCEDURE `project_cost_ledger_compat_migration_20260804`()
BEGIN
  DECLARE v_lock_acquired INT DEFAULT 0;
  DECLARE v_lock_release INT DEFAULT 0;
  DECLARE v_count BIGINT DEFAULT 0;
  DECLARE v_index_count BIGINT DEFAULT 0;
  DECLARE v_index_columns VARCHAR(255) DEFAULT NULL;
  DECLARE v_index_non_unique INT DEFAULT NULL;
  DECLARE v_index_sub_part BIGINT DEFAULT 0;
  DECLARE v_error_message TEXT DEFAULT NULL;

  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    GET DIAGNOSTICS CONDITION 1 v_error_message = MESSAGE_TEXT;
    SET @project_cost_ledger_migration_error = LEFT(v_error_message, 64);
    IF v_lock_acquired = 1 THEN
      SELECT RELEASE_LOCK('project_cost_ledger_compat_migration_20260804') INTO v_lock_release;
    END IF;
  END;

  SELECT GET_LOCK('project_cost_ledger_compat_migration_20260804', 0) INTO v_lock_acquired;
  IF COALESCE(v_lock_acquired, 0) <> 1 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'cost_ledger_migration_lock_unavailable';
  END IF;

  SELECT COUNT(*) INTO v_count
  FROM `information_schema`.`TABLES`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_cost_ledger'
    AND `TABLE_TYPE` = 'BASE TABLE'
    AND `ENGINE` = 'InnoDB';
  IF v_count <> 1 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'cost_ledger_base_table_missing_or_invalid';
  END IF;

  SELECT COUNT(*) INTO v_count
  FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_cost_ledger'
    AND ((`COLUMN_NAME` = 'tenant_id' AND `COLUMN_TYPE` = 'bigint' AND `IS_NULLABLE` = 'NO')
      OR (`COLUMN_NAME` = 'remark' AND `COLUMN_TYPE` = 'varchar(500)' AND `IS_NULLABLE` = 'YES'));
  IF v_count <> 2 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'cost_ledger_base_columns_invalid';
  END IF;

  SELECT COUNT(*) INTO v_count
  FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_cost_ledger'
    AND `COLUMN_NAME` IN ('idempotency_key', 'reverse_flag', 'reverse_source_id')
    AND NOT ((`COLUMN_NAME` = 'idempotency_key' AND `COLUMN_TYPE` = 'varchar(100)'
              AND `IS_NULLABLE` = 'YES' AND `COLUMN_DEFAULT` IS NULL
              AND `COLLATION_NAME` = 'utf8mb4_unicode_ci' AND `EXTRA` = '')
      OR (`COLUMN_NAME` = 'reverse_flag' AND `COLUMN_TYPE` = 'tinyint(1)'
              AND `IS_NULLABLE` = 'NO' AND `COLUMN_DEFAULT` = '0'
              AND `COLLATION_NAME` IS NULL AND `EXTRA` = '')
      OR (`COLUMN_NAME` = 'reverse_source_id' AND `COLUMN_TYPE` = 'bigint'
              AND `IS_NULLABLE` = 'YES' AND `COLUMN_DEFAULT` IS NULL
              AND `COLLATION_NAME` IS NULL AND `EXTRA` = ''));
  IF v_count > 0 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'cost_ledger_compat_column_shape_invalid';
  END IF;

  SELECT COUNT(*) INTO v_count
  FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_cost_ledger'
    AND `COLUMN_NAME` = 'idempotency_key';
  IF v_count = 0 THEN
    ALTER TABLE `project_cost_ledger`
      ADD COLUMN `idempotency_key` VARCHAR(100) NULL COMMENT '幂等键' AFTER `remark`;
  END IF;

  SELECT COUNT(*) INTO v_count
  FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_cost_ledger'
    AND `COLUMN_NAME` = 'reverse_flag';
  IF v_count = 0 THEN
    ALTER TABLE `project_cost_ledger`
      ADD COLUMN `reverse_flag` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否反向流水' AFTER `idempotency_key`;
  END IF;

  SELECT COUNT(*) INTO v_count
  FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_cost_ledger'
    AND `COLUMN_NAME` = 'reverse_source_id';
  IF v_count = 0 THEN
    ALTER TABLE `project_cost_ledger`
      ADD COLUMN `reverse_source_id` BIGINT NULL COMMENT '反向来源流水 ID' AFTER `reverse_flag`;
  END IF;

  SELECT COUNT(*) INTO v_count
  FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_cost_ledger'
    AND ((`COLUMN_NAME` = 'idempotency_key' AND `COLUMN_TYPE` = 'varchar(100)'
          AND `IS_NULLABLE` = 'YES' AND `COLUMN_DEFAULT` IS NULL
          AND `COLLATION_NAME` = 'utf8mb4_unicode_ci' AND `EXTRA` = '')
      OR (`COLUMN_NAME` = 'reverse_flag' AND `COLUMN_TYPE` = 'tinyint(1)'
          AND `IS_NULLABLE` = 'NO' AND `COLUMN_DEFAULT` = '0'
          AND `COLLATION_NAME` IS NULL AND `EXTRA` = '')
      OR (`COLUMN_NAME` = 'reverse_source_id' AND `COLUMN_TYPE` = 'bigint'
          AND `IS_NULLABLE` = 'YES' AND `COLUMN_DEFAULT` IS NULL
          AND `COLLATION_NAME` IS NULL AND `EXTRA` = ''));
  IF v_count <> 3 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'cost_ledger_compat_columns_not_applied';
  END IF;

  SELECT COUNT(*) INTO v_count
  FROM (
    SELECT 1
    FROM `project_cost_ledger`
    WHERE `idempotency_key` IS NOT NULL
    GROUP BY `tenant_id`, `idempotency_key`
    HAVING COUNT(*) > 1
  ) AS idempotency_conflicts;
  IF v_count > 0 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'cost_ledger_idempotency_data_conflict';
  END IF;

  SELECT COUNT(*) INTO v_count
  FROM (
    SELECT 1
    FROM `project_cost_ledger`
    WHERE `reverse_source_id` IS NOT NULL
    GROUP BY `tenant_id`, `reverse_source_id`
    HAVING COUNT(*) > 1
  ) AS reverse_source_conflicts;
  IF v_count > 0 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'cost_ledger_reverse_source_data_conflict';
  END IF;

  SELECT COUNT(*) INTO v_count
  FROM (
    SELECT 1
    FROM `project_cost_ledger`
    GROUP BY `tenant_id`, `source_type`, `source_id`, `cost_type`
    HAVING COUNT(*) > 1
  ) AS source_conflicts;
  IF v_count > 0 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'cost_ledger_source_data_conflict';
  END IF;

  SELECT COUNT(*), GROUP_CONCAT(`COLUMN_NAME` ORDER BY `SEQ_IN_INDEX`),
         MAX(`NON_UNIQUE`), COALESCE(SUM(`SUB_PART` IS NOT NULL), 0)
    INTO v_index_count, v_index_columns, v_index_non_unique, v_index_sub_part
  FROM `information_schema`.`STATISTICS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_cost_ledger'
    AND `INDEX_NAME` = 'uk_cost_ledger_source';
  IF v_index_count = 0 THEN
    ALTER TABLE `project_cost_ledger`
      ADD UNIQUE KEY `uk_cost_ledger_source`
        (`source_type`, `source_id`, `cost_type`, `tenant_id`);
  ELSEIF v_index_count <> 4 OR v_index_columns <> 'source_type,source_id,cost_type,tenant_id'
      OR v_index_non_unique <> 0 OR v_index_sub_part <> 0 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'cost_ledger_source_index_invalid';
  END IF;

  SELECT COUNT(*), GROUP_CONCAT(`COLUMN_NAME` ORDER BY `SEQ_IN_INDEX`),
         MAX(`NON_UNIQUE`), COALESCE(SUM(`SUB_PART` IS NOT NULL), 0)
    INTO v_index_count, v_index_columns, v_index_non_unique, v_index_sub_part
  FROM `information_schema`.`STATISTICS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_cost_ledger'
    AND `INDEX_NAME` = 'uk_cost_ledger_idempotency';
  IF v_index_count = 0 THEN
    ALTER TABLE `project_cost_ledger`
      ADD UNIQUE KEY `uk_cost_ledger_idempotency` (`tenant_id`, `idempotency_key`);
  ELSEIF v_index_count <> 2 OR v_index_columns <> 'tenant_id,idempotency_key'
      OR v_index_non_unique <> 0 OR v_index_sub_part <> 0 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'cost_ledger_idempotency_index_invalid';
  END IF;

  SELECT COUNT(*), GROUP_CONCAT(`COLUMN_NAME` ORDER BY `SEQ_IN_INDEX`),
         MAX(`NON_UNIQUE`), COALESCE(SUM(`SUB_PART` IS NOT NULL), 0)
    INTO v_index_count, v_index_columns, v_index_non_unique, v_index_sub_part
  FROM `information_schema`.`STATISTICS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_cost_ledger'
    AND `INDEX_NAME` = 'uk_cost_ledger_reverse_source';
  IF v_index_count = 0 THEN
    ALTER TABLE `project_cost_ledger`
      ADD UNIQUE KEY `uk_cost_ledger_reverse_source` (`tenant_id`, `reverse_source_id`);
  ELSEIF v_index_count <> 2 OR v_index_columns <> 'tenant_id,reverse_source_id'
      OR v_index_non_unique <> 0 OR v_index_sub_part <> 0 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'cost_ledger_reverse_source_index_invalid';
  END IF;

  SELECT RELEASE_LOCK('project_cost_ledger_compat_migration_20260804') INTO v_lock_release;
  SET v_lock_acquired = 0;
  IF COALESCE(v_lock_release, 0) <> 1 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'cost_ledger_migration_lock_release_failed';
  END IF;
END$$

DELIMITER ;
CALL `project_cost_ledger_compat_migration_20260804`();
DROP PROCEDURE IF EXISTS `project_cost_ledger_compat_migration_20260804`;
SET @project_cost_ledger_migration_failure_sql = IF(
  @project_cost_ledger_migration_error IS NULL,
  'DO 0',
  CONCAT('SELECT 1 FROM `', REPLACE(@project_cost_ledger_migration_error, '`', '``'), '`')
);
PREPARE project_cost_ledger_migration_failure FROM @project_cost_ledger_migration_failure_sql;
EXECUTE project_cost_ledger_migration_failure;
DEALLOCATE PREPARE project_cost_ledger_migration_failure;
