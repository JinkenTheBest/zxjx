-- Approval-lock lookup indexes (2026-07-17).
-- Run db/schema.sql for a fresh installation. This file upgrades an existing project schema.

SET NAMES utf8mb4;

DROP PROCEDURE IF EXISTS `project_approval_lock_indexes_20260717`;
DELIMITER $$

CREATE PROCEDURE `project_approval_lock_indexes_20260717`()
BEGIN
  DECLARE v_required_column_count BIGINT DEFAULT 0;
  DECLARE v_index_part_count BIGINT DEFAULT 0;
  DECLARE v_index_columns VARCHAR(255) DEFAULT NULL;
  DECLARE v_index_non_unique INT DEFAULT NULL;
  DECLARE v_index_prefix_part_count BIGINT DEFAULT 0;
  DECLARE v_index_expression_part_count BIGINT DEFAULT 0;
  DECLARE v_index_visible_part_count BIGINT DEFAULT 0;
  DECLARE v_stmt_prepared BOOLEAN DEFAULT FALSE;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    IF v_stmt_prepared THEN
      DEALLOCATE PREPARE approval_lock_index_stmt;
    END IF;
    RESIGNAL;
  END;

  SELECT COUNT(*) INTO v_required_column_count
  FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND ((`TABLE_NAME` = 'project_cost_apply'
          AND `COLUMN_NAME` IN ('process_instance_id', 'tenant_id'))
      OR (`TABLE_NAME` = 'project_material_requisition'
          AND `COLUMN_NAME` IN ('process_instance_id', 'tenant_id')));
  IF v_required_column_count <> 4 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'APPROVAL_LOCK_INDEX_SCHEMA_MISSING: required tables or columns';
  END IF;

  SELECT COUNT(*),
         GROUP_CONCAT(`COLUMN_NAME` ORDER BY `SEQ_IN_INDEX` SEPARATOR ','),
         MIN(`NON_UNIQUE`),
         COALESCE(SUM(CASE WHEN `SUB_PART` IS NOT NULL THEN 1 ELSE 0 END), 0),
         COALESCE(SUM(CASE WHEN `EXPRESSION` IS NOT NULL THEN 1 ELSE 0 END), 0),
         COALESCE(SUM(CASE WHEN `IS_VISIBLE` = 'YES' THEN 1 ELSE 0 END), 0)
    INTO v_index_part_count, v_index_columns, v_index_non_unique,
         v_index_prefix_part_count, v_index_expression_part_count, v_index_visible_part_count
  FROM `information_schema`.`STATISTICS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_cost_apply'
    AND `INDEX_NAME` = 'idx_cost_apply_process';
  IF v_index_part_count = 0 THEN
    SET @project_approval_lock_index_ddl =
      'ALTER TABLE `project_cost_apply` ADD KEY `idx_cost_apply_process` (`process_instance_id`, `tenant_id`)';
    PREPARE approval_lock_index_stmt FROM @project_approval_lock_index_ddl;
    SET v_stmt_prepared = TRUE;
    EXECUTE approval_lock_index_stmt;
    DEALLOCATE PREPARE approval_lock_index_stmt;
    SET v_stmt_prepared = FALSE;
  ELSEIF v_index_columns <> 'process_instance_id,tenant_id' OR v_index_non_unique <> 1
      OR v_index_part_count <> 2
      OR v_index_prefix_part_count <> 0
      OR v_index_expression_part_count <> 0
      OR v_index_visible_part_count <> 2 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'APPROVAL_LOCK_INDEX_SHAPE_INVALID: idx_cost_apply_process';
  END IF;

  SET v_index_part_count = 0;
  SET v_index_columns = NULL;
  SET v_index_non_unique = NULL;
  SET v_index_prefix_part_count = 0;
  SET v_index_expression_part_count = 0;
  SET v_index_visible_part_count = 0;
  SELECT COUNT(*),
         GROUP_CONCAT(`COLUMN_NAME` ORDER BY `SEQ_IN_INDEX` SEPARATOR ','),
         MIN(`NON_UNIQUE`),
         COALESCE(SUM(CASE WHEN `SUB_PART` IS NOT NULL THEN 1 ELSE 0 END), 0),
         COALESCE(SUM(CASE WHEN `EXPRESSION` IS NOT NULL THEN 1 ELSE 0 END), 0),
         COALESCE(SUM(CASE WHEN `IS_VISIBLE` = 'YES' THEN 1 ELSE 0 END), 0)
    INTO v_index_part_count, v_index_columns, v_index_non_unique,
         v_index_prefix_part_count, v_index_expression_part_count, v_index_visible_part_count
  FROM `information_schema`.`STATISTICS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_cost_apply'
    AND `INDEX_NAME` = 'idx_cost_apply_process';
  IF COALESCE(v_index_columns, '') <> 'process_instance_id,tenant_id'
      OR COALESCE(v_index_non_unique, 0) <> 1
      OR v_index_part_count <> 2
      OR v_index_prefix_part_count <> 0
      OR v_index_expression_part_count <> 0
      OR v_index_visible_part_count <> 2 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'APPROVAL_LOCK_INDEX_CREATE_FAILED: idx_cost_apply_process';
  END IF;

  SET v_index_part_count = 0;
  SET v_index_columns = NULL;
  SET v_index_non_unique = NULL;
  SET v_index_prefix_part_count = 0;
  SET v_index_expression_part_count = 0;
  SET v_index_visible_part_count = 0;
  SELECT COUNT(*),
         GROUP_CONCAT(`COLUMN_NAME` ORDER BY `SEQ_IN_INDEX` SEPARATOR ','),
         MIN(`NON_UNIQUE`),
         COALESCE(SUM(CASE WHEN `SUB_PART` IS NOT NULL THEN 1 ELSE 0 END), 0),
         COALESCE(SUM(CASE WHEN `EXPRESSION` IS NOT NULL THEN 1 ELSE 0 END), 0),
         COALESCE(SUM(CASE WHEN `IS_VISIBLE` = 'YES' THEN 1 ELSE 0 END), 0)
    INTO v_index_part_count, v_index_columns, v_index_non_unique,
         v_index_prefix_part_count, v_index_expression_part_count, v_index_visible_part_count
  FROM `information_schema`.`STATISTICS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_material_requisition'
    AND `INDEX_NAME` = 'idx_requisition_process';
  IF v_index_part_count = 0 THEN
    SET @project_approval_lock_index_ddl =
      'ALTER TABLE `project_material_requisition` ADD KEY `idx_requisition_process` (`process_instance_id`, `tenant_id`)';
    PREPARE approval_lock_index_stmt FROM @project_approval_lock_index_ddl;
    SET v_stmt_prepared = TRUE;
    EXECUTE approval_lock_index_stmt;
    DEALLOCATE PREPARE approval_lock_index_stmt;
    SET v_stmt_prepared = FALSE;
  ELSEIF v_index_columns <> 'process_instance_id,tenant_id' OR v_index_non_unique <> 1
      OR v_index_part_count <> 2
      OR v_index_prefix_part_count <> 0
      OR v_index_expression_part_count <> 0
      OR v_index_visible_part_count <> 2 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'APPROVAL_LOCK_INDEX_SHAPE_INVALID: idx_requisition_process';
  END IF;

  SET v_index_part_count = 0;
  SET v_index_columns = NULL;
  SET v_index_non_unique = NULL;
  SET v_index_prefix_part_count = 0;
  SET v_index_expression_part_count = 0;
  SET v_index_visible_part_count = 0;
  SELECT COUNT(*),
         GROUP_CONCAT(`COLUMN_NAME` ORDER BY `SEQ_IN_INDEX` SEPARATOR ','),
         MIN(`NON_UNIQUE`),
         COALESCE(SUM(CASE WHEN `SUB_PART` IS NOT NULL THEN 1 ELSE 0 END), 0),
         COALESCE(SUM(CASE WHEN `EXPRESSION` IS NOT NULL THEN 1 ELSE 0 END), 0),
         COALESCE(SUM(CASE WHEN `IS_VISIBLE` = 'YES' THEN 1 ELSE 0 END), 0)
    INTO v_index_part_count, v_index_columns, v_index_non_unique,
         v_index_prefix_part_count, v_index_expression_part_count, v_index_visible_part_count
  FROM `information_schema`.`STATISTICS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_material_requisition'
    AND `INDEX_NAME` = 'idx_requisition_process';
  IF COALESCE(v_index_columns, '') <> 'process_instance_id,tenant_id'
      OR COALESCE(v_index_non_unique, 0) <> 1
      OR v_index_part_count <> 2
      OR v_index_prefix_part_count <> 0
      OR v_index_expression_part_count <> 0
      OR v_index_visible_part_count <> 2 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'APPROVAL_LOCK_INDEX_CREATE_FAILED: idx_requisition_process';
  END IF;
END$$

DELIMITER ;
CALL `project_approval_lock_indexes_20260717`();
DROP PROCEDURE IF EXISTS `project_approval_lock_indexes_20260717`;
