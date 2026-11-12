-- PH2-046：公司独立成本；仅新增结构，不改写项目、客户或历史成本。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS project_phase2_company_cost_20260924;
DELIMITER $$
CREATE PROCEDURE project_phase2_company_cost_20260924()
BEGIN
  DECLARE v_lock INT DEFAULT 0;
  DECLARE v_release INT;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    IF v_lock = 1 THEN
      SELECT RELEASE_LOCK('project_phase2_company_cost_20260924') INTO v_release;
    END IF;
    RESIGNAL;
  END;
  IF DATABASE() IS NULL THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '公司成本迁移失败：未选择数据库';
  END IF;
  SELECT GET_LOCK('project_phase2_company_cost_20260924',0) INTO v_lock;
  IF v_lock IS NULL OR v_lock <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '公司成本迁移失败：已有迁移正在执行';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='project_operation_log' AND ENGINE='InnoDB' AND TABLE_TYPE='BASE TABLE') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '公司成本迁移失败：操作记录表缺失或引擎不符';
  END IF;
  CREATE TABLE IF NOT EXISTS project_company_cost (
    id BIGINT NOT NULL AUTO_INCREMENT,
    occur_date DATE NOT NULL COMMENT '费用日期',
    cost_type TEXT NOT NULL COMMENT '用户填写的费用类型',
    amount DECIMAL(18,2) NOT NULL,
    purpose TEXT NULL,
    remark TEXT NULL,
    source_type VARCHAR(32) NOT NULL COMMENT 'MANUAL/MATERIAL_REQUISITION/MONTHLY_EXPENSE',
    source_id BIGINT NULL,
    source_document_id BIGINT NULL,
    request_id VARCHAR(64) COLLATE utf8mb4_bin NULL COMMENT '手工请求幂等标识',
    operator_user_id BIGINT NOT NULL,
    creator VARCHAR(64) DEFAULT '',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater VARCHAR(64) DEFAULT '',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted BIT(1) NOT NULL DEFAULT b'0',
    tenant_id BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY(id),
    UNIQUE KEY uk_company_cost_request(tenant_id,operator_user_id,request_id),
    KEY idx_company_cost_date(tenant_id,occur_date,id),
    KEY idx_company_cost_source(tenant_id,source_type,source_id)
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='公司独立成本（手工提交后不可改）';
  IF (SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='project_company_cost' AND ENGINE='InnoDB' AND TABLE_COLLATION='utf8mb4_unicode_ci') <> 1
    OR (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='project_company_cost') <> 17
    OR (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='project_company_cost' AND (
        (COLUMN_NAME='id' AND COLUMN_TYPE='bigint' AND IS_NULLABLE='NO' AND EXTRA='auto_increment')
        OR (COLUMN_NAME='occur_date' AND COLUMN_TYPE='date' AND IS_NULLABLE='NO')
        OR (COLUMN_NAME='cost_type' AND DATA_TYPE='text' AND IS_NULLABLE='NO')
        OR (COLUMN_NAME='amount' AND COLUMN_TYPE='decimal(18,2)' AND IS_NULLABLE='NO')
        OR (COLUMN_NAME IN ('purpose','remark') AND DATA_TYPE='text' AND IS_NULLABLE='YES')
        OR (COLUMN_NAME='source_type' AND COLUMN_TYPE='varchar(32)' AND IS_NULLABLE='NO')
        OR (COLUMN_NAME IN ('source_id','source_document_id') AND COLUMN_TYPE='bigint' AND IS_NULLABLE='YES')
        OR (COLUMN_NAME='request_id' AND COLUMN_TYPE='varchar(64)' AND COLLATION_NAME='utf8mb4_bin' AND IS_NULLABLE='YES')
        OR (COLUMN_NAME='operator_user_id' AND COLUMN_TYPE='bigint' AND IS_NULLABLE='NO')
        OR (COLUMN_NAME IN ('creator','updater') AND COLUMN_TYPE='varchar(64)')
        OR (COLUMN_NAME='create_time' AND DATA_TYPE='datetime' AND IS_NULLABLE='NO'
          AND LOWER(REPLACE(COLUMN_DEFAULT,'()',''))='current_timestamp' AND EXTRA NOT LIKE '%on update%')
        OR (COLUMN_NAME='update_time' AND DATA_TYPE='datetime' AND IS_NULLABLE='NO'
          AND LOWER(REPLACE(COLUMN_DEFAULT,'()',''))='current_timestamp' AND EXTRA LIKE '%on update CURRENT_TIMESTAMP%')
        OR (COLUMN_NAME='deleted' AND COLUMN_TYPE='bit(1)' AND IS_NULLABLE='NO' AND COLUMN_DEFAULT='b''0''')
        OR (COLUMN_NAME='tenant_id' AND COLUMN_TYPE='bigint' AND IS_NULLABLE='NO' AND COLUMN_DEFAULT='0')
      )) <> 17 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '公司成本迁移失败：已有表字段或引擎不符合约定';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='project_company_cost' AND NON_UNIQUE=0 GROUP BY INDEX_NAME
      HAVING GROUP_CONCAT(COLUMN_NAME ORDER BY SEQ_IN_INDEX)='tenant_id,operator_user_id,request_id' AND SUM(SUB_PART IS NOT NULL)=0)
    OR (SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='project_company_cost' AND INDEX_NAME='PRIMARY' AND COLUMN_NAME='id') <> 1
    OR (SELECT COUNT(*) FROM (SELECT INDEX_NAME FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='project_company_cost' AND NON_UNIQUE=0 GROUP BY INDEX_NAME) keys_found) <> 2 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '公司成本迁移失败：主键或幂等唯一约束不符';
  END IF;
  SELECT RELEASE_LOCK('project_phase2_company_cost_20260924') INTO v_release;
END$$
DELIMITER ;
CALL project_phase2_company_cost_20260924();
DROP PROCEDURE project_phase2_company_cost_20260924;
SELECT '公司成本结构已核对；未修改项目、客户与历史成本' AS result;
