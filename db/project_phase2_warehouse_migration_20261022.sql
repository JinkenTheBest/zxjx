-- PH2-035仓库基础：仅新增真实仓库档案，不映射default，不改旧余额、单据或流水。
-- 必须指定数据库；mysql批处理运行，禁止--force。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS project_phase2_warehouse_20261022;
DELIMITER $$
CREATE PROCEDURE project_phase2_warehouse_20261022()
BEGIN
  DECLARE v_lock INT DEFAULT 0;
  DECLARE v_release INT;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    IF v_lock = 1 THEN
      SELECT RELEASE_LOCK('project_phase2_warehouse_20261022') INTO v_release;
    END IF;
    RESIGNAL;
  END;
  IF DATABASE() IS NULL THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '仓库档案迁移失败：未选择数据库';
  END IF;
  SELECT GET_LOCK('project_phase2_warehouse_20261022', 0) INTO v_lock;
  IF v_lock IS NULL OR v_lock <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '仓库档案迁移失败：已有迁移正在执行';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLES
      WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'project_stock_balance'
      AND TABLE_TYPE = 'BASE TABLE' AND ENGINE = 'InnoDB') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '仓库档案迁移失败：请先核对项目库存余额基础表';
  END IF;

  CREATE TABLE IF NOT EXISTS project_warehouse (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '仓库ID',
    code VARCHAR(64) NOT NULL COMMENT '不可变仓库技术标识',
    name VARCHAR(200) NOT NULL COMMENT '仓库名称',
    status TINYINT NOT NULL DEFAULT 0 COMMENT '状态：0可用，1停用',
    creator VARCHAR(64) DEFAULT '' COMMENT '创建者',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updater VARCHAR(64) DEFAULT '' COMMENT '更新者',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted BIT(1) NOT NULL DEFAULT b'0',
    tenant_id BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_warehouse_tenant_code (tenant_id, code),
    KEY idx_warehouse_tenant_status (tenant_id, status, deleted)
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='项目仓库档案';

  -- 幂等重跑也核对结构；不自动修补同名的不兼容表。
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLES WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_warehouse' AND TABLE_TYPE = 'BASE TABLE'
      AND ENGINE = 'InnoDB' AND TABLE_COLLATION = 'utf8mb4_unicode_ci')
    OR (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_warehouse') <> 10
    OR (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_warehouse' AND (
        (COLUMN_NAME = 'id' AND DATA_TYPE = 'bigint' AND IS_NULLABLE = 'NO' AND EXTRA = 'auto_increment')
        OR (COLUMN_NAME = 'code' AND COLUMN_TYPE = 'varchar(64)' AND IS_NULLABLE = 'NO'
            AND COLLATION_NAME = 'utf8mb4_unicode_ci' AND EXTRA = '')
        OR (COLUMN_NAME = 'name' AND COLUMN_TYPE = 'varchar(200)' AND IS_NULLABLE = 'NO'
            AND COLLATION_NAME = 'utf8mb4_unicode_ci' AND EXTRA = '')
        OR (COLUMN_NAME = 'status' AND DATA_TYPE = 'tinyint' AND IS_NULLABLE = 'NO' AND COLUMN_DEFAULT = '0' AND EXTRA = '')
        OR (COLUMN_NAME IN ('creator','updater') AND COLUMN_TYPE = 'varchar(64)' AND IS_NULLABLE = 'YES' AND EXTRA = '')
        OR (COLUMN_NAME = 'create_time' AND COLUMN_TYPE = 'datetime' AND IS_NULLABLE = 'NO'
            AND LOWER(REPLACE(COLUMN_DEFAULT,'()','')) = 'current_timestamp' AND EXTRA NOT LIKE '%on update%')
        OR (COLUMN_NAME = 'update_time' AND COLUMN_TYPE = 'datetime' AND IS_NULLABLE = 'NO'
            AND LOWER(REPLACE(COLUMN_DEFAULT,'()','')) = 'current_timestamp' AND EXTRA LIKE '%on update CURRENT_TIMESTAMP%')
        OR (COLUMN_NAME = 'deleted' AND COLUMN_TYPE = 'bit(1)' AND IS_NULLABLE = 'NO' AND COLUMN_DEFAULT = 'b''0''' AND EXTRA = '')
        OR (COLUMN_NAME = 'tenant_id' AND DATA_TYPE = 'bigint' AND IS_NULLABLE = 'NO' AND COLUMN_DEFAULT = '0' AND EXTRA = '')
      )) <> 10 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '仓库档案迁移失败：已有仓库表字段或引擎不符合约定';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_warehouse' AND INDEX_NAME = 'PRIMARY'
      GROUP BY INDEX_NAME HAVING GROUP_CONCAT(COLUMN_NAME ORDER BY SEQ_IN_INDEX) = 'id')
    OR NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_warehouse' AND NON_UNIQUE = 0
      GROUP BY INDEX_NAME HAVING GROUP_CONCAT(COLUMN_NAME ORDER BY SEQ_IN_INDEX) = 'tenant_id,code'
        AND SUM(SUB_PART IS NOT NULL) = 0)
    OR (SELECT COUNT(DISTINCT INDEX_NAME) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_warehouse' AND NON_UNIQUE = 0) <> 2
    OR NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_warehouse' AND NON_UNIQUE = 1
      GROUP BY INDEX_NAME HAVING GROUP_CONCAT(COLUMN_NAME ORDER BY SEQ_IN_INDEX) = 'tenant_id,status,deleted'
        AND SUM(SUB_PART IS NOT NULL) = 0) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '仓库档案迁移失败：仓库主键、租户标识唯一键或状态索引不符';
  END IF;
  SELECT RELEASE_LOCK('project_phase2_warehouse_20261022') INTO v_release;
  SET v_lock = 0;
END$$
DELIMITER ;
CALL project_phase2_warehouse_20261022();
DROP PROCEDURE project_phase2_warehouse_20261022;
SELECT '仓库档案结构核对完成；未映射default、未修改旧业务数据、未自动分配权限' AS result;
