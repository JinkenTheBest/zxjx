-- PH2-009：维修普通工费独立来源。仅新增结构，不改写历史成本。
-- 必须指定数据库；mysql 批处理运行，禁止 --force。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS project_phase2_repair_labor_20260923;
DELIMITER $$
CREATE PROCEDURE project_phase2_repair_labor_20260923()
BEGIN
  DECLARE v_lock INT DEFAULT 0;
  DECLARE v_release INT;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    IF v_lock = 1 THEN
      SELECT RELEASE_LOCK('project_phase2_repair_labor_20260923') INTO v_release;
    END IF;
    RESIGNAL;
  END;
  IF DATABASE() IS NULL THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '维修工费迁移失败：未选择数据库';
  END IF;
  SELECT GET_LOCK('project_phase2_repair_labor_20260923', 0) INTO v_lock;
  IF v_lock IS NULL OR v_lock <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '维修工费迁移失败：已有迁移正在执行';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME IN ('project_base','project_cost_ledger','project_cost_revision')
      AND TABLE_TYPE = 'BASE TABLE' AND ENGINE = 'InnoDB') <> 3 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '维修工费迁移失败：项目或成本基础表缺失，请先执行前置迁移';
  END IF;

  CREATE TABLE IF NOT EXISTS project_repair_labor (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '维修工费记录ID',
    project_id BIGINT NOT NULL COMMENT '维修项目ID',
    amount DECIMAL(18,2) NOT NULL COMMENT '普通工费金额',
    fee_date DATE NOT NULL COMMENT '费用归属日期',
    operator_user_id BIGINT NOT NULL COMMENT '录入人员ID',
    request_id VARCHAR(64) NOT NULL COMMENT '提交幂等标识',
    creator VARCHAR(64) DEFAULT '' COMMENT '创建者',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '系统创建时间',
    updater VARCHAR(64) DEFAULT '' COMMENT '更新者',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '系统更新时间',
    deleted BIT(1) NOT NULL DEFAULT b'0',
    tenant_id BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_repair_labor_request (tenant_id, project_id, operator_user_id, request_id),
    KEY idx_repair_labor_project_date (tenant_id, project_id, fee_date, id)
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='维修项目普通工费记录';

  -- 已有不兼容表明确拒绝；不自动改字段、唯一键或历史记录。
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLES WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_repair_labor' AND TABLE_TYPE = 'BASE TABLE'
      AND ENGINE = 'InnoDB' AND TABLE_COLLATION = 'utf8mb4_unicode_ci')
    OR (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_repair_labor') <> 12
    OR (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_repair_labor' AND (
        (COLUMN_NAME = 'id' AND COLUMN_TYPE = 'bigint' AND IS_NULLABLE = 'NO' AND EXTRA = 'auto_increment')
        OR (COLUMN_NAME IN ('project_id','operator_user_id') AND COLUMN_TYPE = 'bigint'
            AND IS_NULLABLE = 'NO' AND COLUMN_DEFAULT IS NULL AND EXTRA = '')
        OR (COLUMN_NAME = 'amount' AND COLUMN_TYPE = 'decimal(18,2)' AND IS_NULLABLE = 'NO'
            AND COLUMN_DEFAULT IS NULL AND EXTRA = '')
        OR (COLUMN_NAME = 'fee_date' AND COLUMN_TYPE = 'date' AND IS_NULLABLE = 'NO'
            AND COLUMN_DEFAULT IS NULL AND EXTRA = '')
        OR (COLUMN_NAME = 'request_id' AND COLUMN_TYPE = 'varchar(64)' AND IS_NULLABLE = 'NO'
            AND COLUMN_DEFAULT IS NULL AND COLLATION_NAME = 'utf8mb4_unicode_ci' AND EXTRA = '')
        OR (COLUMN_NAME IN ('creator','updater') AND COLUMN_TYPE = 'varchar(64)' AND IS_NULLABLE = 'YES' AND EXTRA = '')
        OR (COLUMN_NAME = 'create_time' AND COLUMN_TYPE = 'datetime' AND IS_NULLABLE = 'NO'
            AND LOWER(REPLACE(COLUMN_DEFAULT,'()','')) = 'current_timestamp' AND EXTRA NOT LIKE '%on update%')
        OR (COLUMN_NAME = 'update_time' AND COLUMN_TYPE = 'datetime' AND IS_NULLABLE = 'NO'
            AND LOWER(REPLACE(COLUMN_DEFAULT,'()','')) = 'current_timestamp' AND EXTRA LIKE '%on update CURRENT_TIMESTAMP%')
        OR (COLUMN_NAME = 'deleted' AND COLUMN_TYPE = 'bit(1)' AND IS_NULLABLE = 'NO' AND COLUMN_DEFAULT = 'b''0''' AND EXTRA = '')
        OR (COLUMN_NAME = 'tenant_id' AND COLUMN_TYPE = 'bigint' AND IS_NULLABLE = 'NO' AND COLUMN_DEFAULT = '0' AND EXTRA = '')
      )) <> 12 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '维修工费迁移失败：已有工费表字段或引擎不符合约定';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_repair_labor' AND INDEX_NAME = 'PRIMARY'
      GROUP BY INDEX_NAME HAVING GROUP_CONCAT(COLUMN_NAME ORDER BY SEQ_IN_INDEX) = 'id')
    OR NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_repair_labor' AND NON_UNIQUE = 0
      GROUP BY INDEX_NAME HAVING GROUP_CONCAT(COLUMN_NAME ORDER BY SEQ_IN_INDEX) = 'tenant_id,project_id,operator_user_id,request_id'
        AND SUM(SUB_PART IS NOT NULL) = 0)
    OR (SELECT COUNT(DISTINCT INDEX_NAME) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_repair_labor' AND NON_UNIQUE = 0) <> 2
    OR NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_repair_labor' AND NON_UNIQUE = 1
      GROUP BY INDEX_NAME HAVING GROUP_CONCAT(COLUMN_NAME ORDER BY SEQ_IN_INDEX) = 'tenant_id,project_id,fee_date,id'
        AND SUM(SUB_PART IS NOT NULL) = 0) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '维修工费迁移失败：工费主键、幂等唯一键或查询索引不符';
  END IF;
  SELECT RELEASE_LOCK('project_phase2_repair_labor_20260923') INTO v_release;
  SET v_lock = 0;
END$$
DELIMITER ;
CALL project_phase2_repair_labor_20260923();
DROP PROCEDURE project_phase2_repair_labor_20260923;
SELECT '维修普通工费结构核对完成；未修改历史项目及成本' AS result;
