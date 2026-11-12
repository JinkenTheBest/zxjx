-- PH2-026：申请阶段未定价，仅放宽空值，不变更精度或历史价格。
-- 指定数据库运行；禁止 --force。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS project_phase2_purchase_unpriced_20261008;
DELIMITER $$
CREATE PROCEDURE project_phase2_purchase_unpriced_20261008()
BEGIN
  DECLARE v_lock INT DEFAULT 0;
  DECLARE v_release INT;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    IF v_lock = 1 THEN
      SELECT RELEASE_LOCK('project_phase2_purchase_unpriced_20261008') INTO v_release;
    END IF;
    RESIGNAL;
  END;
  IF DATABASE() IS NULL THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '采购禁价迁移失败：未选择数据库';
  END IF;
  SELECT GET_LOCK('project_phase2_purchase_unpriced_20261008', 0) INTO v_lock;
  IF v_lock IS NULL OR v_lock <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '采购禁价迁移失败：已有迁移正在执行';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='project_plan_purchase_item' AND TABLE_TYPE='BASE TABLE' AND ENGINE='InnoDB') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '采购禁价迁移失败：采购明细前置表缺失';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='project_plan_purchase_item' AND COLUMN_NAME='unit_price'
      AND COLUMN_TYPE='decimal(18,2)' AND COLUMN_DEFAULT IS NULL AND EXTRA='' AND COLUMN_COMMENT='') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '采购禁价迁移失败：单价列结构不符合约定';
  END IF;
  IF EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='project_plan_purchase_item' AND COLUMN_NAME='unit_price' AND IS_NULLABLE='NO') THEN
    ALTER TABLE project_plan_purchase_item MODIFY COLUMN unit_price DECIMAL(18,2) NULL;
  END IF;
  SELECT RELEASE_LOCK('project_phase2_purchase_unpriced_20261008') INTO v_release;
  SET v_lock=0;
END$$
DELIMITER ;
CALL project_phase2_purchase_unpriced_20261008();
DROP PROCEDURE project_phase2_purchase_unpriced_20261008;
SELECT '采购单价允许为空；精度和历史价格保持不变' AS result;
