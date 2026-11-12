-- PH2-025：仅增加采购明细显式归属，不推断或回填历史值。
-- 指定数据库运行；禁止 --force。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS project_phase2_purchase_owner_20261008;
DELIMITER $$
CREATE PROCEDURE project_phase2_purchase_owner_20261008()
BEGIN
  DECLARE v_lock INT DEFAULT 0;
  DECLARE v_release INT;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    IF v_lock = 1 THEN
      SELECT RELEASE_LOCK('project_phase2_purchase_owner_20261008') INTO v_release;
    END IF;
    RESIGNAL;
  END;
  IF DATABASE() IS NULL THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '采购归属迁移失败：未选择数据库';
  END IF;
  SELECT GET_LOCK('project_phase2_purchase_owner_20261008', 0) INTO v_lock;
  IF v_lock IS NULL OR v_lock <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '采购归属迁移失败：已有迁移正在执行';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLES WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_plan_purchase_item' AND TABLE_TYPE = 'BASE TABLE' AND ENGINE = 'InnoDB') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '采购归属迁移失败：采购明细前置表缺失';
  END IF;
  IF EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_plan_purchase_item' AND COLUMN_NAME = 'owner_type'
      AND (COLUMN_TYPE <> 'varchar(16)' OR IS_NULLABLE <> 'YES' OR COLUMN_DEFAULT IS NOT NULL OR EXTRA <> '')) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '采购归属迁移失败：已有归属列结构不符合约定';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_plan_purchase_item' AND COLUMN_NAME = 'owner_type') THEN
    ALTER TABLE project_plan_purchase_item ADD COLUMN owner_type VARCHAR(16) NULL COMMENT '采购归属 PROJECT/COMPANY，历史记录不回填';
  END IF;
  SELECT RELEASE_LOCK('project_phase2_purchase_owner_20261008') INTO v_release;
  SET v_lock = 0;
END$$
DELIMITER ;
CALL project_phase2_purchase_owner_20261008();
DROP PROCEDURE project_phase2_purchase_owner_20261008;
SELECT '采购归属结构核对完成；未回填历史数据' AS result;
