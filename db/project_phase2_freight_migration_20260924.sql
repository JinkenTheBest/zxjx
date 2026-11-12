-- PH2-049：运费主单及项目分配；仅新增结构，不改写历史成本。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS project_phase2_freight_20260924;
DELIMITER $$
CREATE PROCEDURE project_phase2_freight_20260924()
BEGIN
  DECLARE v_lock INT DEFAULT 0;
  DECLARE v_release INT;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    IF v_lock = 1 THEN
      SELECT RELEASE_LOCK('project_phase2_freight_20260924') INTO v_release;
    END IF;
    RESIGNAL;
  END;
  IF DATABASE() IS NULL THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '运费迁移失败：未选择数据库';
  END IF;
  SELECT GET_LOCK('project_phase2_freight_20260924',0) INTO v_lock;
  IF v_lock IS NULL OR v_lock <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '运费迁移失败：已有迁移正在执行';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME IN ('project_base','project_cost_ledger','project_cost_revision','project_operation_log')
      AND ENGINE='InnoDB' AND TABLE_TYPE='BASE TABLE') <> 4 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '运费迁移失败：项目、成本基础或操作记录表缺失';
  END IF;
  CREATE TABLE IF NOT EXISTS project_freight (
    id BIGINT NOT NULL AUTO_INCREMENT,
    occur_date DATE NOT NULL COMMENT '发生日期，精确到日',
    direction VARCHAR(16) NOT NULL COMMENT 'INBOUND回厂/OUTBOUND出厂',
    total_amount DECIMAL(18,2) NOT NULL,
    attachment_urls JSON NOT NULL,
    request_id VARCHAR(64) COLLATE utf8mb4_bin NOT NULL,
    operator_user_id BIGINT NOT NULL,
    creator VARCHAR(64) DEFAULT '',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater VARCHAR(64) DEFAULT '',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted BIT(1) NOT NULL DEFAULT b'0',
    tenant_id BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY(id),
    UNIQUE KEY uk_freight_request(tenant_id,operator_user_id,request_id),
    KEY idx_freight_date(tenant_id,occur_date,id)
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='运费主单（提交后不可改）';
  CREATE TABLE IF NOT EXISTS project_freight_allocation (
    id BIGINT NOT NULL AUTO_INCREMENT,
    freight_id BIGINT NOT NULL,
    project_id BIGINT NOT NULL,
    allocated_amount DECIMAL(18,2) NOT NULL,
    creator VARCHAR(64) DEFAULT '',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater VARCHAR(64) DEFAULT '',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted BIT(1) NOT NULL DEFAULT b'0',
    tenant_id BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY(id),
    UNIQUE KEY uk_freight_project(tenant_id,freight_id,project_id),
    KEY idx_freight_project(tenant_id,project_id,freight_id)
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='运费项目分配事实';
  IF (SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME IN ('project_freight','project_freight_allocation') AND ENGINE='InnoDB'
      AND TABLE_COLLATION='utf8mb4_unicode_ci') <> 2
    OR (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME IN ('project_freight','project_freight_allocation')) <> 23
    OR (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME IN ('project_freight','project_freight_allocation') AND (
        (COLUMN_NAME='id' AND COLUMN_TYPE='bigint' AND IS_NULLABLE='NO' AND EXTRA='auto_increment')
        OR (COLUMN_NAME IN ('freight_id','project_id','operator_user_id') AND COLUMN_TYPE='bigint' AND IS_NULLABLE='NO')
        OR (COLUMN_NAME IN ('total_amount','allocated_amount') AND COLUMN_TYPE='decimal(18,2)' AND IS_NULLABLE='NO')
        OR (COLUMN_NAME='occur_date' AND COLUMN_TYPE='date' AND IS_NULLABLE='NO')
        OR (COLUMN_NAME='direction' AND COLUMN_TYPE='varchar(16)' AND IS_NULLABLE='NO')
        OR (COLUMN_NAME='attachment_urls' AND DATA_TYPE='json' AND IS_NULLABLE='NO')
        OR (COLUMN_NAME='request_id' AND COLUMN_TYPE='varchar(64)' AND COLLATION_NAME='utf8mb4_bin' AND IS_NULLABLE='NO')
        OR (COLUMN_NAME IN ('creator','updater') AND COLUMN_TYPE='varchar(64)')
        OR (COLUMN_NAME='create_time' AND DATA_TYPE='datetime' AND IS_NULLABLE='NO'
          AND LOWER(REPLACE(COLUMN_DEFAULT,'()',''))='current_timestamp' AND EXTRA NOT LIKE '%on update%')
        OR (COLUMN_NAME='update_time' AND DATA_TYPE='datetime' AND IS_NULLABLE='NO'
          AND LOWER(REPLACE(COLUMN_DEFAULT,'()',''))='current_timestamp' AND EXTRA LIKE '%on update CURRENT_TIMESTAMP%')
        OR (COLUMN_NAME='deleted' AND COLUMN_TYPE='bit(1)' AND IS_NULLABLE='NO' AND COLUMN_DEFAULT='b''0''')
        OR (COLUMN_NAME='tenant_id' AND COLUMN_TYPE='bigint' AND IS_NULLABLE='NO' AND COLUMN_DEFAULT='0')
      )) <> 23 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '运费迁移失败：已有表字段或引擎不符合约定';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='project_freight' AND NON_UNIQUE=0 GROUP BY INDEX_NAME
      HAVING GROUP_CONCAT(COLUMN_NAME ORDER BY SEQ_IN_INDEX)='tenant_id,operator_user_id,request_id' AND SUM(SUB_PART IS NOT NULL)=0)
    OR NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='project_freight_allocation' AND NON_UNIQUE=0 GROUP BY INDEX_NAME
      HAVING GROUP_CONCAT(COLUMN_NAME ORDER BY SEQ_IN_INDEX)='tenant_id,freight_id,project_id' AND SUM(SUB_PART IS NOT NULL)=0)
    OR (SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME IN ('project_freight','project_freight_allocation') AND INDEX_NAME='PRIMARY' AND COLUMN_NAME='id') <> 2
    OR (SELECT COUNT(*) FROM (SELECT TABLE_NAME,INDEX_NAME FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME IN ('project_freight','project_freight_allocation') AND NON_UNIQUE=0 GROUP BY TABLE_NAME,INDEX_NAME) keys_found) <> 4 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '运费迁移失败：主键或幂等唯一约束不符';
  END IF;
  SELECT RELEASE_LOCK('project_phase2_freight_20260924') INTO v_release;
END$$
DELIMITER ;
CALL project_phase2_freight_20260924();
DROP PROCEDURE project_phase2_freight_20260924;
SELECT '运费结构已核对；未修改历史项目与成本' AS result;
