-- PH2-029 A：独立回退脚本，默认不执行。必须先停止公司采购入库写入并单独审核授权。
-- 任意公司记录（含逻辑删除）存在均拒绝回退，不删除或改归属；禁止 --force。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS project_purchase_inbound_company_rollback_20261027;
DELIMITER $$
CREATE PROCEDURE project_purchase_inbound_company_rollback_20261027()
BEGIN
  DECLARE v_lock INT DEFAULT 0;
  DECLARE v_release INT;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    IF v_lock = 1 THEN
      SELECT RELEASE_LOCK('project_purchase_inbound_company_20261027') INTO v_release;
    END IF;
    RESIGNAL;
  END;
  IF DATABASE() IS NULL THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '公司采购入库回退失败：未选择数据库';
  END IF;
  SELECT GET_LOCK('project_purchase_inbound_company_20261027', 0) INTO v_lock;
  IF v_lock IS NULL OR v_lock <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '公司采购入库回退失败：已有迁移或回退正在执行';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='project_purchase_inbound' AND TABLE_TYPE='BASE TABLE' AND ENGINE='InnoDB') <> 1
    OR (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='project_purchase_inbound' AND COLUMN_NAME='project_id'
      AND COLUMN_TYPE='bigint' AND IS_NULLABLE IN ('YES','NO') AND COLUMN_DEFAULT IS NULL
      AND EXTRA='' AND COLUMN_COMMENT='') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '公司采购入库回退失败：原入库表或项目列结构不符合约定';
  END IF;
  IF EXISTS (SELECT 1 FROM project_purchase_inbound WHERE project_id IS NULL) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '公司采购入库回退失败：仍存在公司入库记录，禁止恢复项目必填';
  END IF;
  IF EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='project_purchase_inbound' AND COLUMN_NAME='project_id' AND IS_NULLABLE='YES') THEN
    ALTER TABLE project_purchase_inbound MODIFY COLUMN project_id BIGINT NOT NULL;
  END IF;
  SELECT RELEASE_LOCK('project_purchase_inbound_company_20261027') INTO v_release;
  SET v_lock=0;
END$$
DELIMITER ;
CALL project_purchase_inbound_company_rollback_20261027();
DROP PROCEDURE project_purchase_inbound_company_rollback_20261027;
SELECT '公司采购入库回退完成；项目列恢复必填，未删除或改写任何业务记录' AS result;
