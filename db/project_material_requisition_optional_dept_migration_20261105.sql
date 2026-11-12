-- PH2-032：仅放宽领料申请部门列为可空；不回填、不改历史部门，不使用 0 代替空部门。
-- 指定数据库执行；禁止 --force。共享库执行前须备份指定库的领料表结构及数据，并取得具体单列 DDL 授权。
-- MySQL DDL 自动提交，不能用事务回滚；ALTER TABLE 可能等待或持有元数据锁。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS project_material_requisition_optional_dept_20261105;
DELIMITER $$
CREATE PROCEDURE project_material_requisition_optional_dept_20261105()
BEGIN
  DECLARE v_lock INT DEFAULT 0;
  DECLARE v_release INT;
  DECLARE v_comment_hex VARCHAR(64);
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    IF v_lock = 1 THEN
      SELECT RELEASE_LOCK('project_material_requisition_optional_dept_20261105') INTO v_release;
    END IF;
    RESIGNAL;
  END;
  IF DATABASE() IS NULL THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '领料部门迁移失败：未选择数据库';
  END IF;
  SELECT GET_LOCK('project_material_requisition_optional_dept_20261105', 0) INTO v_lock;
  IF v_lock IS NULL OR v_lock <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '领料部门迁移失败：已有迁移正在执行';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='project_material_requisition' AND TABLE_TYPE='BASE TABLE' AND ENGINE='InnoDB') <> 1
    OR (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='project_material_requisition' AND COLUMN_NAME='applicant_dept_id'
      AND COLUMN_TYPE='bigint' AND IS_NULLABLE IN ('YES','NO') AND COLUMN_DEFAULT IS NULL
      AND EXTRA='' AND HEX(COLUMN_COMMENT) IN ('E794B3E8AFB7E983A8E997A8','C3A7E2809DC2B3C3A8C2AFC2B7C3A9C692C2A8C3A9E28094C2A8')) <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '领料部门迁移失败：原领料表或部门列结构不符合约定';
  END IF;
  SELECT HEX(COLUMN_COMMENT) INTO v_comment_hex FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='project_material_requisition' AND COLUMN_NAME='applicant_dept_id';
  IF EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='project_material_requisition' AND COLUMN_NAME='applicant_dept_id' AND IS_NULLABLE='NO') THEN
    -- 固定分支原样保留正常中文或已核验的历史乱码；不修正注释，不拼接动态 SQL。
    IF v_comment_hex='E794B3E8AFB7E983A8E997A8' THEN
      ALTER TABLE project_material_requisition MODIFY COLUMN applicant_dept_id BIGINT NULL DEFAULT NULL COMMENT '申请部门';
    ELSE
      ALTER TABLE project_material_requisition MODIFY COLUMN applicant_dept_id BIGINT NULL DEFAULT NULL COMMENT 'ç”³è¯·éƒ¨é—¨';
    END IF;
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='project_material_requisition' AND TABLE_TYPE='BASE TABLE' AND ENGINE='InnoDB') <> 1
    OR (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='project_material_requisition' AND COLUMN_NAME='applicant_dept_id'
      AND COLUMN_TYPE='bigint' AND IS_NULLABLE='YES' AND COLUMN_DEFAULT IS NULL
      AND EXTRA='' AND HEX(COLUMN_COMMENT)=v_comment_hex) <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '领料部门迁移失败：迁移后部门列结构不符合约定';
  END IF;
  SELECT RELEASE_LOCK('project_material_requisition_optional_dept_20261105') INTO v_release;
  SET v_lock=0;
END$$
DELIMITER ;
CALL project_material_requisition_optional_dept_20261105();
DROP PROCEDURE project_material_requisition_optional_dept_20261105;
SELECT '领料申请部门列已核对为可空；迁移未改写历史部门值' AS result;
