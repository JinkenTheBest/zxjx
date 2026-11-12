-- PH2-032 M：仅允许公司领料项目列为空；历史项目、计划关联、数量与金额不改写。
-- 指定数据库执行；禁止 --force；共享库执行须另行授权。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS project_material_requisition_company_20261028;
DELIMITER $$
CREATE PROCEDURE project_material_requisition_company_20261028()
BEGIN
  DECLARE v_lock INT DEFAULT 0;
  DECLARE v_release INT;
  DECLARE v_comment_hex VARCHAR(64);
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    IF v_lock = 1 THEN
      SELECT RELEASE_LOCK('project_material_requisition_company_20261028') INTO v_release;
    END IF;
    RESIGNAL;
  END;
  IF DATABASE() IS NULL THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '公司领料迁移失败：未选择数据库';
  END IF;
  SELECT GET_LOCK('project_material_requisition_company_20261028', 0) INTO v_lock;
  IF v_lock IS NULL OR v_lock <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '公司领料迁移失败：已有迁移或回退正在执行';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='project_material_requisition' AND TABLE_TYPE='BASE TABLE' AND ENGINE='InnoDB') <> 1
    OR (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='project_material_requisition' AND COLUMN_NAME='project_id'
      AND COLUMN_TYPE='bigint' AND IS_NULLABLE IN ('YES','NO') AND COLUMN_DEFAULT IS NULL
      AND EXTRA='' AND HEX(COLUMN_COMMENT) IN ('E9A1B9E79BAE204944','C3A9C2A1C2B9C3A7E280BAC2AE204944')) <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '公司领料迁移失败：原领料表或项目列结构不符合约定';
  END IF;
  SELECT HEX(COLUMN_COMMENT) INTO v_comment_hex FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='project_material_requisition' AND COLUMN_NAME='project_id';
  IF EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='project_material_requisition' AND COLUMN_NAME='project_id' AND IS_NULLABLE='NO') THEN
    -- 固定分支原样保留两种已核注释；不修正历史乱码，不拼接动态 SQL。
    IF v_comment_hex='E9A1B9E79BAE204944' THEN
      ALTER TABLE project_material_requisition MODIFY COLUMN project_id BIGINT NULL DEFAULT NULL COMMENT '项目 ID';
    ELSE
      ALTER TABLE project_material_requisition MODIFY COLUMN project_id BIGINT NULL DEFAULT NULL COMMENT 'é¡¹ç›® ID';
    END IF;
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='project_material_requisition' AND TABLE_TYPE='BASE TABLE' AND ENGINE='InnoDB') <> 1
    OR (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='project_material_requisition' AND COLUMN_NAME='project_id'
      AND COLUMN_TYPE='bigint' AND IS_NULLABLE='YES' AND COLUMN_DEFAULT IS NULL
      AND EXTRA='' AND HEX(COLUMN_COMMENT)=v_comment_hex) <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '公司领料迁移失败：迁移后项目列结构不符合约定';
  END IF;
  SELECT RELEASE_LOCK('project_material_requisition_company_20261028') INTO v_release;
  SET v_lock=0;
END$$
DELIMITER ;
CALL project_material_requisition_company_20261028();
DROP PROCEDURE project_material_requisition_company_20261028;
SELECT '公司领料项目列已核对为可空；历史项目、计划关联、数量和金额未改写' AS result;
