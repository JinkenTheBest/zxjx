-- Restore the deleted marker required by the authoritative material-item schema
-- before seed.sql and material-item queries use the historical table.
USE `ruoyi-vue-pro`;

SET NAMES utf8mb4;

DROP PROCEDURE IF EXISTS `project_material_requisition_item_compat_migration_20260813`;
DELIMITER $$
CREATE PROCEDURE `project_material_requisition_item_compat_migration_20260813`()
BEGIN
  DECLARE lock_acquired INT DEFAULT 0;
  DECLARE lock_release INT DEFAULT 0;
  DECLARE table_count INT DEFAULT 0;
  DECLARE column_count INT DEFAULT 0;
  DECLARE valid_column_count INT DEFAULT 0;

  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    IF lock_acquired = 1 THEN
      SELECT RELEASE_LOCK('project_material_requisition_item_compat_migration_20260813') INTO lock_release;
    END IF;
    RESIGNAL;
  END;

  SELECT GET_LOCK('project_material_requisition_item_compat_migration_20260813', 0) INTO lock_acquired;
  IF COALESCE(lock_acquired, 0) <> 1 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'project_material_requisition_item_compat_migration_lock_unavailable';
  END IF;

  SELECT COUNT(*) INTO table_count
  FROM information_schema.tables
  WHERE table_schema = DATABASE()
    AND table_name = 'project_material_requisition_item'
    AND table_type = 'BASE TABLE'
    AND engine = 'InnoDB';

  IF table_count = 0 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'Compatibility migration requires project_material_requisition_item';
  END IF;

  SELECT COUNT(*) INTO column_count
  FROM information_schema.columns
  WHERE table_schema = DATABASE()
    AND table_name = 'project_material_requisition_item'
    AND column_name = 'deleted';

  SELECT COUNT(*) INTO valid_column_count
  FROM information_schema.columns
  WHERE table_schema = DATABASE()
    AND table_name = 'project_material_requisition_item'
    AND column_name = 'deleted'
    AND data_type = 'bit'
    AND column_type = 'bit(1)'
    AND is_nullable = 'NO'
    AND column_default = 'b''0''';

  IF column_count > 0 AND valid_column_count = 0 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'Incompatible project_material_requisition_item.deleted column; refusing migration';
  END IF;

  IF column_count = 0 THEN
    ALTER TABLE project_material_requisition_item
      ADD COLUMN deleted BIT(1) NOT NULL DEFAULT b'0' COMMENT '是否删除' AFTER remark;
  END IF;

  SELECT RELEASE_LOCK('project_material_requisition_item_compat_migration_20260813') INTO lock_release;
  SET lock_acquired = 0;
  IF COALESCE(lock_release, 0) <> 1 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'project_material_requisition_item_compat_migration_lock_release_failed';
  END IF;
END$$
DELIMITER ;

CALL `project_material_requisition_item_compat_migration_20260813`();
DROP PROCEDURE IF EXISTS `project_material_requisition_item_compat_migration_20260813`;
