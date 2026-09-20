-- Project custom index logical-delete compatibility upgrade (2026-08-04).
-- Adds the field required by ProjectTenantDO without inserting business data.
-- Safe to run repeatedly; an incompatible existing field fails explicitly.

SET NAMES utf8mb4;
SET @project_custom_index_migration_error = NULL;

DROP PROCEDURE IF EXISTS `project_custom_index_compat_migration_20260804`;
DELIMITER $$

CREATE PROCEDURE `project_custom_index_compat_migration_20260804`()
BEGIN
  DECLARE v_lock_acquired INT DEFAULT 0;
  DECLARE v_lock_release INT DEFAULT 0;
  DECLARE v_count BIGINT DEFAULT 0;
  DECLARE v_error_message TEXT DEFAULT NULL;

  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    GET DIAGNOSTICS CONDITION 1 v_error_message = MESSAGE_TEXT;
    SET @project_custom_index_migration_error = LEFT(v_error_message, 64);
    IF v_lock_acquired = 1 THEN
      SELECT RELEASE_LOCK('project_custom_index_compat_migration_20260804') INTO v_lock_release;
    END IF;
  END;

  SELECT GET_LOCK('project_custom_index_compat_migration_20260804', 0) INTO v_lock_acquired;
  IF COALESCE(v_lock_acquired, 0) <> 1 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'custom_index_migration_lock_unavailable';
  END IF;

  SELECT COUNT(*) INTO v_count
  FROM `information_schema`.`TABLES`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_custom_index'
    AND `TABLE_TYPE` = 'BASE TABLE'
    AND `ENGINE` = 'InnoDB'
    AND `TABLE_COLLATION` = 'utf8mb4_unicode_ci';
  IF v_count <> 1 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'custom_index_base_table_missing_or_invalid';
  END IF;

  SELECT COUNT(*) INTO v_count
  FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_custom_index'
    AND ((`COLUMN_NAME` = 'id' AND `COLUMN_TYPE` = 'bigint' AND `IS_NULLABLE` = 'NO'
          AND `EXTRA` = 'auto_increment')
      OR (`COLUMN_NAME` = 'object_code' AND `COLUMN_TYPE` = 'varchar(64)' AND `IS_NULLABLE` = 'NO'
          AND `COLLATION_NAME` = 'utf8mb4_unicode_ci')
      OR (`COLUMN_NAME` = 'data_id' AND `COLUMN_TYPE` = 'bigint' AND `IS_NULLABLE` = 'NO')
      OR (`COLUMN_NAME` = 'field_code' AND `COLUMN_TYPE` = 'varchar(64)' AND `IS_NULLABLE` = 'NO'
          AND `COLLATION_NAME` = 'utf8mb4_unicode_ci')
      OR (`COLUMN_NAME` = 'field_value_text' AND `COLUMN_TYPE` = 'varchar(500)' AND `IS_NULLABLE` = 'YES'
          AND `COLLATION_NAME` = 'utf8mb4_unicode_ci')
      OR (`COLUMN_NAME` = 'field_value_number' AND `COLUMN_TYPE` = 'decimal(18,4)' AND `IS_NULLABLE` = 'YES')
      OR (`COLUMN_NAME` = 'field_value_date' AND `COLUMN_TYPE` = 'date' AND `IS_NULLABLE` = 'YES')
      OR (`COLUMN_NAME` = 'field_value_datetime' AND `COLUMN_TYPE` = 'datetime' AND `IS_NULLABLE` = 'YES')
      OR (`COLUMN_NAME` = 'tenant_id' AND `COLUMN_TYPE` = 'bigint' AND `IS_NULLABLE` = 'NO'
          AND `COLUMN_DEFAULT` = '0'));
  IF v_count <> 9 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'custom_index_base_columns_invalid';
  END IF;

  SELECT COUNT(*) INTO v_count
  FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_custom_index'
    AND `COLUMN_NAME` = 'deleted'
    AND NOT (`COLUMN_TYPE` = 'bit(1)' AND `IS_NULLABLE` = 'NO'
             AND `COLUMN_DEFAULT` = 'b''0''' AND `COLLATION_NAME` IS NULL AND `EXTRA` = '');
  IF v_count > 0 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'custom_index_deleted_column_invalid';
  END IF;

  SELECT COUNT(*) INTO v_count
  FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_custom_index'
    AND `COLUMN_NAME` = 'deleted';
  IF v_count = 0 THEN
    ALTER TABLE `project_custom_index`
      ADD COLUMN `deleted` BIT(1) NOT NULL DEFAULT b'0' COMMENT '是否删除'
      AFTER `field_value_datetime`;
  END IF;

  SELECT COUNT(*) INTO v_count
  FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_custom_index'
    AND `COLUMN_NAME` = 'deleted'
    AND `COLUMN_TYPE` = 'bit(1)'
    AND `IS_NULLABLE` = 'NO'
    AND `COLUMN_DEFAULT` = 'b''0'''
    AND `COLLATION_NAME` IS NULL
    AND `EXTRA` = '';
  IF v_count <> 1 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'custom_index_deleted_column_not_applied';
  END IF;

  SELECT RELEASE_LOCK('project_custom_index_compat_migration_20260804') INTO v_lock_release;
  SET v_lock_acquired = 0;
  IF COALESCE(v_lock_release, 0) <> 1 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'custom_index_migration_lock_release_failed';
  END IF;
END$$

DELIMITER ;
CALL `project_custom_index_compat_migration_20260804`();
DROP PROCEDURE IF EXISTS `project_custom_index_compat_migration_20260804`;
SET @project_custom_index_migration_failure_sql = IF(
  @project_custom_index_migration_error IS NULL,
  'DO 0',
  CONCAT('SELECT 1 FROM `', REPLACE(@project_custom_index_migration_error, '`', '``'), '`')
);
PREPARE project_custom_index_migration_failure FROM @project_custom_index_migration_failure_sql;
EXECUTE project_custom_index_migration_failure;
DEALLOCATE PREPARE project_custom_index_migration_failure;
