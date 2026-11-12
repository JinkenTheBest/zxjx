-- PH2-006：仅增加稳定客户引用；旧项目逐项手工关联，不迁移旧名称。
-- 指定数据库执行，禁止 --force。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS project_phase2_project_customer_20260922;
DELIMITER $$
CREATE PROCEDURE project_phase2_project_customer_20260922()
BEGIN
  DECLARE v_lock INT DEFAULT 0;
  DECLARE v_release INT;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    IF v_lock = 1 THEN
      SELECT RELEASE_LOCK('project_phase2_project_customer_20260922') INTO v_release;
    END IF;
    RESIGNAL;
  END;
  IF DATABASE() IS NULL THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '项目客户关联迁移失败：未选择数据库';
  END IF;
  SELECT GET_LOCK('project_phase2_project_customer_20260922', 0) INTO v_lock;
  IF v_lock IS NULL OR v_lock <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '项目客户关联迁移失败：已有迁移正在执行';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME IN ('project_base', 'project_customer') AND TABLE_TYPE = 'BASE TABLE'
      AND ENGINE = 'InnoDB') <> 2 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '项目客户关联迁移失败：缺少项目表或PH2-004客户表';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_customer' AND (
        (COLUMN_NAME IN ('id','tenant_id') AND DATA_TYPE = 'bigint' AND IS_NULLABLE = 'NO'
          AND COLUMN_TYPE NOT LIKE '%unsigned%')
        OR (COLUMN_NAME = 'customer_name' AND COLUMN_TYPE = 'varchar(255)' AND IS_NULLABLE = 'NO')
        OR (COLUMN_NAME = 'deleted' AND COLUMN_TYPE = 'bit(1)' AND IS_NULLABLE = 'NO'))) <> 4
    OR (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_base' AND (
        (COLUMN_NAME IN ('id','tenant_id') AND DATA_TYPE = 'bigint' AND IS_NULLABLE = 'NO'
          AND COLUMN_TYPE NOT LIKE '%unsigned%')
        OR (COLUMN_NAME = 'deleted' AND COLUMN_TYPE = 'bit(1)' AND IS_NULLABLE = 'NO'))) <> 3 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '项目客户关联迁移失败：前置项目或客户字段结构不符';
  END IF;
  -- 先核对全部已有结构，避免发现同名索引不兼容时已执行新增字段。
  IF EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_base' AND COLUMN_NAME = 'customer_id')
    AND NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_base' AND COLUMN_NAME = 'customer_id' AND DATA_TYPE = 'bigint'
      AND COLUMN_TYPE NOT LIKE '%unsigned%' AND IS_NULLABLE = 'YES' AND COLUMN_DEFAULT IS NULL AND EXTRA = '') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '项目客户关联迁移失败：已有customer_id结构不符';
  END IF;
  IF EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_base' AND INDEX_NAME = 'idx_project_tenant_customer')
    AND NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_base' AND INDEX_NAME = 'idx_project_tenant_customer'
      GROUP BY INDEX_NAME HAVING GROUP_CONCAT(COLUMN_NAME ORDER BY SEQ_IN_INDEX) = 'tenant_id,customer_id,deleted'
        AND MIN(NON_UNIQUE) = 1 AND SUM(SUB_PART IS NOT NULL) = 0 AND MIN(INDEX_TYPE) = 'BTREE') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '项目客户关联迁移失败：已有租户客户索引结构不符';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_base' AND COLUMN_NAME = 'customer_id') THEN
    ALTER TABLE project_base ADD COLUMN customer_id BIGINT NULL COMMENT '当前关联客户ID';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_base' AND INDEX_NAME = 'idx_project_tenant_customer') THEN
    ALTER TABLE project_base ADD INDEX idx_project_tenant_customer (tenant_id, customer_id, deleted);
  END IF;
  SELECT RELEASE_LOCK('project_phase2_project_customer_20260922') INTO v_release;
  SET v_lock = 0;
END$$
DELIMITER ;
CALL project_phase2_project_customer_20260922();
DROP PROCEDURE project_phase2_project_customer_20260922;
SELECT '项目客户关联结构核对完成；未改写旧客户名称或自动归集项目' AS result;
