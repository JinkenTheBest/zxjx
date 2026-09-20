-- Restore the persistent first real approval-node facts required by the plan approval gate.
USE `ruoyi-vue-pro`;

SET NAMES utf8mb4;

DROP PROCEDURE IF EXISTS `project_plan_approval_node_gate_migration_20260813`;
DELIMITER $$
CREATE PROCEDURE `project_plan_approval_node_gate_migration_20260813`()
BEGIN
  DECLARE lock_acquired INT DEFAULT 0;
  DECLARE lock_release INT DEFAULT 0;
  DECLARE table_count INT DEFAULT 0;
  DECLARE completed_count INT DEFAULT 0;
  DECLARE task_id_count INT DEFAULT 0;
  DECLARE definition_key_count INT DEFAULT 0;
  DECLARE completed_valid INT DEFAULT 0;
  DECLARE task_id_valid INT DEFAULT 0;
  DECLARE definition_key_valid INT DEFAULT 0;

  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    IF lock_acquired = 1 THEN
      SELECT RELEASE_LOCK('project_plan_approval_node_gate_migration_20260813') INTO lock_release;
    END IF;
    RESIGNAL;
  END;

  SELECT GET_LOCK('project_plan_approval_node_gate_migration_20260813', 0) INTO lock_acquired;
  IF COALESCE(lock_acquired, 0) <> 1 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'project_plan_approval_node_gate_migration_lock_unavailable';
  END IF;

  SELECT COUNT(*) INTO table_count
  FROM information_schema.tables
  WHERE table_schema = DATABASE()
    AND table_name = 'project_plan_approval'
    AND table_type = 'BASE TABLE'
    AND engine = 'InnoDB';

  IF table_count = 0 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'Compatibility migration requires project_plan_approval';
  END IF;

  SELECT COUNT(*) INTO completed_count
  FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'project_plan_approval' AND column_name = 'first_node_completed_at';
  SELECT COUNT(*) INTO task_id_count
  FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'project_plan_approval' AND column_name = 'first_node_task_id';
  SELECT COUNT(*) INTO definition_key_count
  FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'project_plan_approval' AND column_name = 'first_node_definition_key';

  SELECT COUNT(*) INTO completed_valid
  FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'project_plan_approval' AND column_name = 'first_node_completed_at'
    AND data_type = 'datetime' AND is_nullable = 'YES' AND column_default IS NULL;
  SELECT COUNT(*) INTO task_id_valid
  FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'project_plan_approval' AND column_name = 'first_node_task_id'
    AND data_type = 'varchar' AND character_maximum_length = 64 AND is_nullable = 'YES' AND column_default IS NULL;
  SELECT COUNT(*) INTO definition_key_valid
  FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'project_plan_approval' AND column_name = 'first_node_definition_key'
    AND data_type = 'varchar' AND character_maximum_length = 255 AND is_nullable = 'YES' AND column_default IS NULL;

  IF (completed_count > 0 AND completed_valid = 0)
     OR (task_id_count > 0 AND task_id_valid = 0)
     OR (definition_key_count > 0 AND definition_key_valid = 0) THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'Incompatible project_plan_approval node-gate column; refusing migration';
  END IF;

  IF completed_count = 0 THEN
    ALTER TABLE project_plan_approval
      ADD COLUMN first_node_completed_at DATETIME NULL COMMENT '首个真实审批节点完成时间' AFTER remark;
  END IF;
  IF task_id_count = 0 THEN
    ALTER TABLE project_plan_approval
      ADD COLUMN first_node_task_id VARCHAR(64) NULL COMMENT '首个真实审批节点任务 ID' AFTER first_node_completed_at;
  END IF;
  IF definition_key_count = 0 THEN
    ALTER TABLE project_plan_approval
      ADD COLUMN first_node_definition_key VARCHAR(255) NULL COMMENT '首个真实审批节点定义 key' AFTER first_node_task_id;
  END IF;

  SELECT RELEASE_LOCK('project_plan_approval_node_gate_migration_20260813') INTO lock_release;
  SET lock_acquired = 0;
  IF COALESCE(lock_release, 0) <> 1 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'project_plan_approval_node_gate_migration_lock_release_failed';
  END IF;
END$$
DELIMITER ;

CALL `project_plan_approval_node_gate_migration_20260813`();
DROP PROCEDURE IF EXISTS `project_plan_approval_node_gate_migration_20260813`;
