-- Restore the deleted marker required by the authoritative form-field schema
-- before seed.sql updates existing form-field rows.
USE `ruoyi-vue-pro`;

SET NAMES utf8mb4;

DROP PROCEDURE IF EXISTS `project_form_field_compat_migration_20260811`;
DELIMITER $$
CREATE PROCEDURE `project_form_field_compat_migration_20260811`()
BEGIN
  DECLARE lock_acquired INT DEFAULT 0;
  DECLARE lock_release INT DEFAULT 0;
  DECLARE table_count INT DEFAULT 0;
  DECLARE column_count INT DEFAULT 0;
  DECLARE valid_column_count INT DEFAULT 0;
  DECLARE error_message TEXT DEFAULT NULL;

  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    GET DIAGNOSTICS CONDITION 1 error_message = MESSAGE_TEXT;
    IF lock_acquired = 1 THEN
      SELECT RELEASE_LOCK('project_form_field_compat_migration_20260811') INTO lock_release;
    END IF;
    RESIGNAL;
  END;

  SELECT GET_LOCK('project_form_field_compat_migration_20260811', 0) INTO lock_acquired;
  IF COALESCE(lock_acquired, 0) <> 1 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'form_field_compat_migration_lock_unavailable';
  END IF;

  SELECT COUNT(*) INTO table_count
  FROM information_schema.tables
  WHERE table_schema = DATABASE()
    AND table_name = 'project_form_field_def'
    AND table_type = 'BASE TABLE'
    AND engine = 'InnoDB';

  IF table_count = 0 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'Compatibility migration requires project_form_field_def';
  END IF;

  SELECT COUNT(*) INTO column_count
  FROM information_schema.columns
  WHERE table_schema = DATABASE()
    AND table_name = 'project_form_field_def'
    AND column_name = 'deleted';

  SELECT COUNT(*) INTO valid_column_count
  FROM information_schema.columns
  WHERE table_schema = DATABASE()
    AND table_name = 'project_form_field_def'
    AND column_name = 'deleted'
    AND data_type = 'bit'
    AND column_type = 'bit(1)'
    AND is_nullable = 'NO'
    AND column_default = 'b''0''';

  IF column_count > 0 AND valid_column_count = 0 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'Incompatible project_form_field_def.deleted column; refusing migration';
  END IF;

  IF column_count = 0 THEN
    ALTER TABLE project_form_field_def
      ADD COLUMN deleted BIT(1) NOT NULL DEFAULT b'0' COMMENT '是否删除' AFTER sort_no;
  END IF;

  SELECT RELEASE_LOCK('project_form_field_compat_migration_20260811') INTO lock_release;
  SET lock_acquired = 0;
  IF COALESCE(lock_release, 0) <> 1 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'form_field_compat_migration_lock_release_failed';
  END IF;
END$$
DELIMITER ;

CALL `project_form_field_compat_migration_20260811`();
DROP PROCEDURE IF EXISTS `project_form_field_compat_migration_20260811`;
