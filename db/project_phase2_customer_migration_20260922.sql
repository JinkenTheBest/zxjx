-- PH2-004：客户档案。只新增结构，不归集或改写旧项目。
-- 必须指定数据库；mysql 批处理运行，禁止 --force。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS project_phase2_customer_20260922;
DELIMITER $$
CREATE PROCEDURE project_phase2_customer_20260922()
BEGIN
  DECLARE v_lock INT DEFAULT 0;
  DECLARE v_release INT;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    IF v_lock = 1 THEN
      SELECT RELEASE_LOCK('project_phase2_customer_20260922') INTO v_release;
    END IF;
    RESIGNAL;
  END;
  IF DATABASE() IS NULL THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '客户档案迁移失败：未选择数据库';
  END IF;
  SELECT GET_LOCK('project_phase2_customer_20260922', 0) INTO v_lock;
  IF v_lock IS NULL OR v_lock <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '客户档案迁移失败：已有迁移正在执行';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLES
      WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'project_cost_revision'
      AND TABLE_TYPE = 'BASE TABLE' AND ENGINE = 'InnoDB') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '客户档案迁移失败：请先执行成本基础迁移';
  END IF;

  CREATE TABLE IF NOT EXISTS project_customer (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '客户ID',
    customer_name VARCHAR(255) NOT NULL COMMENT '客户名称',
    customer_date DATE NOT NULL COMMENT '客户业务创建日期',
    creator VARCHAR(64) DEFAULT '' COMMENT '创建者',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '系统创建时间',
    updater VARCHAR(64) DEFAULT '' COMMENT '更新者',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '系统更新时间',
    deleted BIT(1) NOT NULL DEFAULT b'0',
    tenant_id BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_customer_tenant_name (tenant_id, customer_name, deleted)
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='项目客户档案';

  -- 重复执行也核对结构；已有同名但不兼容的表必须明确失败。
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLES WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_customer' AND TABLE_TYPE = 'BASE TABLE'
      AND ENGINE = 'InnoDB' AND TABLE_COLLATION = 'utf8mb4_unicode_ci')
    OR (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_customer') <> 9
    OR (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_customer' AND (
        (COLUMN_NAME = 'id' AND DATA_TYPE = 'bigint' AND IS_NULLABLE = 'NO' AND EXTRA = 'auto_increment')
        OR (COLUMN_NAME = 'customer_name' AND COLUMN_TYPE = 'varchar(255)' AND IS_NULLABLE = 'NO'
            AND COLLATION_NAME = 'utf8mb4_unicode_ci' AND EXTRA = '')
        OR (COLUMN_NAME = 'customer_date' AND COLUMN_TYPE = 'date' AND IS_NULLABLE = 'NO' AND EXTRA = '')
        OR (COLUMN_NAME IN ('creator','updater') AND COLUMN_TYPE = 'varchar(64)' AND IS_NULLABLE = 'YES' AND EXTRA = '')
        OR (COLUMN_NAME = 'create_time' AND COLUMN_TYPE = 'datetime' AND IS_NULLABLE = 'NO'
            AND LOWER(REPLACE(COLUMN_DEFAULT,'()','')) = 'current_timestamp'
            AND EXTRA NOT LIKE '%on update%')
        OR (COLUMN_NAME = 'update_time' AND COLUMN_TYPE = 'datetime' AND IS_NULLABLE = 'NO'
            AND LOWER(REPLACE(COLUMN_DEFAULT,'()','')) = 'current_timestamp'
            AND EXTRA LIKE '%on update CURRENT_TIMESTAMP%')
        OR (COLUMN_NAME = 'deleted' AND COLUMN_TYPE = 'bit(1)' AND IS_NULLABLE = 'NO' AND COLUMN_DEFAULT = 'b''0''' AND EXTRA = '')
        OR (COLUMN_NAME = 'tenant_id' AND DATA_TYPE = 'bigint' AND IS_NULLABLE = 'NO' AND COLUMN_DEFAULT = '0' AND EXTRA = '')
      )) <> 9 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '客户档案迁移失败：已有客户表字段或引擎不符合约定';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_customer' AND INDEX_NAME = 'PRIMARY'
      GROUP BY INDEX_NAME HAVING GROUP_CONCAT(COLUMN_NAME ORDER BY SEQ_IN_INDEX) = 'id')
    OR NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_customer' AND NON_UNIQUE = 0
      GROUP BY INDEX_NAME HAVING GROUP_CONCAT(COLUMN_NAME ORDER BY SEQ_IN_INDEX) = 'tenant_id,customer_name,deleted'
        AND SUM(SUB_PART IS NOT NULL) = 0)
    OR (SELECT COUNT(DISTINCT INDEX_NAME) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_customer' AND NON_UNIQUE = 0) <> 2 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '客户档案迁移失败：客户主键或租户名称唯一键不符';
  END IF;
  SELECT RELEASE_LOCK('project_phase2_customer_20260922') INTO v_release;
  SET v_lock = 0;
END$$
DELIMITER ;
CALL project_phase2_customer_20260922();
DROP PROCEDURE project_phase2_customer_20260922;
SELECT '客户档案结构核对完成；未修改旧项目，未自动分配角色权限' AS result;
