-- Project plan/采购/外协 approval contract upgrade (2026-08-24).
-- Adds nullable business fields without rewriting existing approval history.

SET NAMES utf8mb4;
SET @project_plan_approval_contract_migration_error = NULL;

DROP PROCEDURE IF EXISTS `project_plan_approval_contract_migration_20260824`;
DELIMITER $$

CREATE PROCEDURE `project_plan_approval_contract_migration_20260824`()
BEGIN
  DECLARE v_lock_acquired INT DEFAULT 0;
  DECLARE v_lock_release INT DEFAULT 0;
  DECLARE v_table_count BIGINT DEFAULT 0;
  DECLARE v_column_count BIGINT DEFAULT 0;
  DECLARE v_index_count BIGINT DEFAULT 0;
  DECLARE v_index_columns VARCHAR(255) DEFAULT NULL;
  DECLARE v_error_message TEXT DEFAULT NULL;

  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    GET DIAGNOSTICS CONDITION 1 v_error_message = MESSAGE_TEXT;
    SET @project_plan_approval_contract_migration_error = LEFT(v_error_message, 64);
    IF v_lock_acquired = 1 THEN
      SELECT RELEASE_LOCK('project_plan_approval_contract_migration_20260824') INTO v_lock_release;
    END IF;
  END;

  SELECT GET_LOCK('project_plan_approval_contract_migration_20260824', 0) INTO v_lock_acquired;
  IF COALESCE(v_lock_acquired, 0) <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'plan_approval_contract_migration_lock_unavailable';
  END IF;

  SELECT COUNT(*) INTO v_table_count
  FROM information_schema.tables
  WHERE table_schema = DATABASE()
    AND table_name = 'project_plan_approval'
    AND table_type = 'BASE TABLE'
    AND engine = 'InnoDB';
  IF v_table_count <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'project_plan_approval_contract_table_missing';
  END IF;

  SELECT COUNT(*) INTO v_column_count FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'project_plan_approval' AND column_name = 'source_id';
  IF v_column_count = 0 THEN
    SET @project_plan_approval_contract_ddl =
      'ALTER TABLE project_plan_approval ADD COLUMN source_id BIGINT NULL COMMENT ''来源 ID'' AFTER project_id';
    PREPARE project_plan_approval_contract_stmt FROM @project_plan_approval_contract_ddl;
    EXECUTE project_plan_approval_contract_stmt;
    DEALLOCATE PREPARE project_plan_approval_contract_stmt;
  END IF;

  SELECT COUNT(*) INTO v_column_count FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'project_plan_approval' AND column_name = 'supplier';
  IF v_column_count = 0 THEN
    SET @project_plan_approval_contract_ddl =
      'ALTER TABLE project_plan_approval ADD COLUMN supplier VARCHAR(200) NULL COMMENT ''供应商'' AFTER plan_type';
    PREPARE project_plan_approval_contract_stmt FROM @project_plan_approval_contract_ddl;
    EXECUTE project_plan_approval_contract_stmt;
    DEALLOCATE PREPARE project_plan_approval_contract_stmt;
  END IF;

  SELECT COUNT(*) INTO v_column_count FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'project_plan_approval' AND column_name = 'amount';
  IF v_column_count = 0 THEN
    SET @project_plan_approval_contract_ddl =
      'ALTER TABLE project_plan_approval ADD COLUMN amount DECIMAL(18,2) NULL COMMENT ''申请金额'' AFTER supplier';
    PREPARE project_plan_approval_contract_stmt FROM @project_plan_approval_contract_ddl;
    EXECUTE project_plan_approval_contract_stmt;
    DEALLOCATE PREPARE project_plan_approval_contract_stmt;
  END IF;

  SELECT COUNT(*) INTO v_column_count FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'project_plan_approval' AND column_name = 'budget';
  IF v_column_count = 0 THEN
    SET @project_plan_approval_contract_ddl =
      'ALTER TABLE project_plan_approval ADD COLUMN budget DECIMAL(18,2) NULL COMMENT ''预算金额'' AFTER amount';
    PREPARE project_plan_approval_contract_stmt FROM @project_plan_approval_contract_ddl;
    EXECUTE project_plan_approval_contract_stmt;
    DEALLOCATE PREPARE project_plan_approval_contract_stmt;
  END IF;

  SELECT COUNT(*) INTO v_column_count FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'project_plan_approval' AND column_name = 'reason';
  IF v_column_count = 0 THEN
    SET @project_plan_approval_contract_ddl =
      'ALTER TABLE project_plan_approval ADD COLUMN reason VARCHAR(2000) NULL COMMENT ''申请原因'' AFTER content';
    PREPARE project_plan_approval_contract_stmt FROM @project_plan_approval_contract_ddl;
    EXECUTE project_plan_approval_contract_stmt;
    DEALLOCATE PREPARE project_plan_approval_contract_stmt;
  END IF;

  SELECT COUNT(*) INTO v_column_count FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'project_plan_approval' AND column_name = 'attachment_urls';
  IF v_column_count = 0 THEN
    SET @project_plan_approval_contract_ddl =
      'ALTER TABLE project_plan_approval ADD COLUMN attachment_urls JSON NULL COMMENT ''附件地址列表'' AFTER reason';
    PREPARE project_plan_approval_contract_stmt FROM @project_plan_approval_contract_ddl;
    EXECUTE project_plan_approval_contract_stmt;
    DEALLOCATE PREPARE project_plan_approval_contract_stmt;
  END IF;

  SELECT COUNT(*) INTO v_column_count
  FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'project_plan_approval'
    AND ((column_name = 'source_id' AND data_type = 'bigint' AND is_nullable = 'YES')
      OR (column_name = 'supplier' AND data_type = 'varchar' AND character_maximum_length = 200 AND is_nullable = 'YES')
      OR (column_name = 'amount' AND column_type = 'decimal(18,2)' AND is_nullable = 'YES')
      OR (column_name = 'budget' AND column_type = 'decimal(18,2)' AND is_nullable = 'YES')
      OR (column_name = 'reason' AND data_type = 'varchar' AND character_maximum_length = 2000 AND is_nullable = 'YES')
      OR (column_name = 'attachment_urls' AND data_type = 'json' AND is_nullable = 'YES'));
  IF v_column_count <> 6 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'project_plan_approval_contract_column_shape_invalid';
  END IF;

  SELECT COUNT(*) INTO v_index_count
  FROM information_schema.statistics
  WHERE table_schema = DATABASE() AND table_name = 'project_plan_approval'
    AND index_name = 'idx_plan_approval_source';
  IF v_index_count = 0 THEN
    ALTER TABLE project_plan_approval ADD KEY idx_plan_approval_source (source_id, tenant_id);
  END IF;

  SELECT GROUP_CONCAT(column_name ORDER BY seq_in_index SEPARATOR ',') INTO v_index_columns
  FROM information_schema.statistics
  WHERE table_schema = DATABASE() AND table_name = 'project_plan_approval'
    AND index_name = 'idx_plan_approval_source';
  IF v_index_columns <> 'source_id,tenant_id' THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'project_plan_approval_contract_index_shape_invalid';
  END IF;

  SELECT RELEASE_LOCK('project_plan_approval_contract_migration_20260824') INTO v_lock_release;
  SET v_lock_acquired = 0;
  IF COALESCE(v_lock_release, 0) <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'plan_approval_contract_migration_lock_release_failed';
  END IF;
END$$

DELIMITER ;
CALL `project_plan_approval_contract_migration_20260824`();
DROP PROCEDURE IF EXISTS `project_plan_approval_contract_migration_20260824`;
SET @project_plan_approval_contract_migration_failure_sql = IF(
  @project_plan_approval_contract_migration_error IS NULL,
  'DO 0',
  CONCAT('SELECT 1 FROM `', REPLACE(@project_plan_approval_contract_migration_error, '`', '``'), '`')
);
PREPARE project_plan_approval_contract_migration_failure
  FROM @project_plan_approval_contract_migration_failure_sql;
EXECUTE project_plan_approval_contract_migration_failure;
DEALLOCATE PREPARE project_plan_approval_contract_migration_failure;
