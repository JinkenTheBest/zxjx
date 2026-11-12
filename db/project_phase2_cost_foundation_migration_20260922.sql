-- PH2-001：成本事实关联及独立修订历史。只增加结构，不更改业务数据。
-- 金额沿用现有流水 DECIMAL(18,2)，不决定 D04 仓库精度。
-- 使用 mysql 批处理执行，禁止 --force；DDL 隐式提交，恢复方式见同名说明。
SET NAMES utf8mb4;

DROP PROCEDURE IF EXISTS project_phase2_cost_foundation_20260922;
DELIMITER $$
CREATE PROCEDURE project_phase2_cost_foundation_20260922()
BEGIN
  DECLARE v_lock INT DEFAULT 0;
  DECLARE v_release INT;
  DECLARE v_revision_exists INT DEFAULT 0;
  DECLARE v_invalid VARCHAR(128);
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    DROP TEMPORARY TABLE IF EXISTS ph2_cost_expected_column;
    IF v_lock = 1 THEN
      SELECT RELEASE_LOCK('project_phase2_cost_foundation_20260922') INTO v_release;
    END IF;
    RESIGNAL;
  END;

  IF DATABASE() IS NULL THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '成本基础迁移失败：未选择数据库';
  END IF;
  SELECT GET_LOCK('project_phase2_cost_foundation_20260922', 0) INTO v_lock;
  IF v_lock IS NULL OR v_lock <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '成本基础迁移失败：已有迁移正在执行';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLES
      WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'project_cost_ledger'
        AND TABLE_TYPE = 'BASE TABLE' AND ENGINE = 'InnoDB') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '成本基础迁移失败：缺少 InnoDB 成本流水表';
  END IF;
  SELECT COUNT(*) INTO v_revision_exists FROM information_schema.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'project_cost_revision';
  IF v_revision_exists = 1 AND NOT EXISTS (SELECT 1 FROM information_schema.TABLES
      WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'project_cost_revision'
        AND TABLE_TYPE = 'BASE TABLE' AND ENGINE = 'InnoDB') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '成本基础迁移失败：修订表类型或引擎不符';
  END IF;

  -- 在任何业务表 DDL 前检查全部依赖；允许新增字段尚不存在。
  CREATE TEMPORARY TABLE ph2_cost_expected_column (
    table_name VARCHAR(64) NOT NULL, column_name VARCHAR(64) NOT NULL,
    column_type VARCHAR(64) NOT NULL, nullable VARCHAR(3) NOT NULL,
    optional_column BOOLEAN NOT NULL DEFAULT FALSE,
    PRIMARY KEY (table_name, column_name)
  );
  INSERT INTO ph2_cost_expected_column VALUES
    ('project_cost_ledger', 'id', 'bigint', 'NO', FALSE),
    ('project_cost_ledger', 'project_id', 'bigint', 'NO', FALSE),
    ('project_cost_ledger', 'source_type', 'varchar(50)', 'NO', FALSE),
    ('project_cost_ledger', 'source_id', 'bigint', 'NO', FALSE),
    ('project_cost_ledger', 'cost_type', 'varchar(64)', 'NO', FALSE),
    ('project_cost_ledger', 'amount', 'decimal(18,2)', 'NO', FALSE),
    ('project_cost_ledger', 'work_hours', 'decimal(18,4)', 'YES', FALSE),
    ('project_cost_ledger', 'occur_date', 'date', 'NO', FALSE),
    ('project_cost_ledger', 'remark', 'varchar(500)', 'YES', FALSE),
    ('project_cost_ledger', 'idempotency_key', 'varchar(100)', 'YES', FALSE),
    ('project_cost_ledger', 'reverse_flag', 'tinyint(1)', 'NO', FALSE),
    ('project_cost_ledger', 'reverse_source_id', 'bigint', 'YES', FALSE),
    ('project_cost_ledger', 'creator', 'varchar(64)', 'YES', FALSE),
    ('project_cost_ledger', 'updater', 'varchar(64)', 'YES', FALSE),
    ('project_cost_ledger', 'create_time', 'datetime', 'NO', FALSE),
    ('project_cost_ledger', 'update_time', 'datetime', 'NO', FALSE),
    ('project_cost_ledger', 'deleted', 'bit(1)', 'NO', FALSE),
    ('project_cost_ledger', 'tenant_id', 'bigint', 'NO', FALSE),
    ('project_cost_ledger', 'source_document_id', 'bigint', 'YES', TRUE),
    ('project_cost_ledger', 'person_id', 'bigint', 'YES', TRUE),
    ('project_cost_revision', 'id', 'bigint', 'NO', FALSE),
    ('project_cost_revision', 'ledger_id', 'bigint', 'NO', FALSE),
    ('project_cost_revision', 'revision_key', 'varchar(100)', 'NO', FALSE),
    ('project_cost_revision', 'before_amount', 'decimal(18,2)', 'NO', FALSE),
    ('project_cost_revision', 'after_amount', 'decimal(18,2)', 'NO', FALSE),
    ('project_cost_revision', 'reason', 'varchar(500)', 'NO', FALSE),
    ('project_cost_revision', 'creator', 'varchar(64)', 'YES', FALSE),
    ('project_cost_revision', 'updater', 'varchar(64)', 'YES', FALSE),
    ('project_cost_revision', 'create_time', 'datetime', 'NO', FALSE),
    ('project_cost_revision', 'update_time', 'datetime', 'NO', FALSE),
    ('project_cost_revision', 'deleted', 'bit(1)', 'NO', FALSE),
    ('project_cost_revision', 'tenant_id', 'bigint', 'NO', FALSE);
  SELECT MIN(CONCAT(e.table_name, '.', e.column_name)) INTO v_invalid
    FROM ph2_cost_expected_column e
    LEFT JOIN information_schema.COLUMNS c ON c.TABLE_SCHEMA = DATABASE()
      AND c.TABLE_NAME = e.table_name AND c.COLUMN_NAME = e.column_name
    WHERE (e.table_name = 'project_cost_ledger' OR v_revision_exists = 1)
      AND ((c.COLUMN_NAME IS NULL AND NOT e.optional_column)
        OR (c.COLUMN_NAME IS NOT NULL AND
          (REPLACE(c.COLUMN_TYPE, 'bigint(20)', 'bigint') <> e.column_type
           OR c.IS_NULLABLE <> e.nullable
           OR c.EXTRA LIKE '%GENERATED%' AND c.EXTRA NOT LIKE '%DEFAULT_GENERATED%'
           OR (e.column_name = 'id' AND c.EXTRA NOT LIKE '%auto_increment%')
           OR (e.optional_column AND (c.COLUMN_DEFAULT IS NOT NULL OR c.EXTRA <> '')))));
  IF v_invalid IS NOT NULL THEN
    SET v_invalid = CONCAT('成本基础迁移失败：字段缺失或不符 ', v_invalid);
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = v_invalid;
  END IF;
  -- 已有修订表必须满足审计默认值，不能用 IF NOT EXISTS 掩盖错误结构。
  IF v_revision_exists = 1 AND EXISTS (SELECT 1 FROM information_schema.COLUMNS
      WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'project_cost_revision'
        AND ((COLUMN_NAME IN ('create_time', 'update_time')
              AND NOT (LOWER(REPLACE(COLUMN_DEFAULT, '()', '')) <=> 'current_timestamp'))
          OR (COLUMN_NAME = 'update_time' AND EXTRA NOT LIKE '%on update CURRENT_TIMESTAMP%')
          OR (COLUMN_NAME = 'deleted' AND NOT (COLUMN_DEFAULT <=> 'b''0'''))
          OR (COLUMN_NAME = 'tenant_id' AND NOT (COLUMN_DEFAULT <=> '0')))) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '成本基础迁移失败：修订表审计默认值不符';
  END IF;

  SELECT MIN(CONCAT(e.table_name, '.', e.index_name)) INTO v_invalid
    FROM (
      SELECT 'project_cost_ledger' table_name, 'PRIMARY' index_name, 'id' columns_list, 0 non_unique
      UNION ALL SELECT 'project_cost_ledger', 'uk_cost_ledger_source', 'source_type,source_id,cost_type,tenant_id', 0
      UNION ALL SELECT 'project_cost_ledger', 'uk_cost_ledger_idempotency', 'tenant_id,idempotency_key', 0
      UNION ALL SELECT 'project_cost_ledger', 'uk_cost_ledger_reverse_source', 'tenant_id,reverse_source_id', 0
      UNION ALL SELECT 'project_cost_revision', 'PRIMARY', 'id', 0
      UNION ALL SELECT 'project_cost_revision', 'uk_cost_revision_key', 'tenant_id,revision_key', 0
      UNION ALL SELECT 'project_cost_revision', 'idx_cost_revision_ledger', 'tenant_id,ledger_id,id', 1
    ) e LEFT JOIN (
      SELECT TABLE_NAME, INDEX_NAME, MIN(NON_UNIQUE) non_unique,
        GROUP_CONCAT(COLUMN_NAME ORDER BY SEQ_IN_INDEX SEPARATOR ',') columns_list,
        SUM(SUB_PART IS NOT NULL) prefixes
      FROM information_schema.STATISTICS WHERE TABLE_SCHEMA = DATABASE()
        AND TABLE_NAME IN ('project_cost_ledger', 'project_cost_revision')
      GROUP BY TABLE_NAME, INDEX_NAME
    ) s ON s.TABLE_NAME = e.table_name AND s.INDEX_NAME = e.index_name
    WHERE (e.table_name = 'project_cost_ledger' OR v_revision_exists = 1)
      AND (s.INDEX_NAME IS NULL OR s.non_unique <> e.non_unique
        OR s.columns_list <> e.columns_list OR s.prefixes <> 0);
  IF v_invalid IS NOT NULL THEN
    SET v_invalid = CONCAT('成本基础迁移失败：索引缺失或不符 ', v_invalid);
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = v_invalid;
  END IF;

  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_cost_ledger' AND COLUMN_NAME = 'source_document_id') THEN
    ALTER TABLE project_cost_ledger ADD COLUMN source_document_id BIGINT NULL COMMENT '来源头单 ID';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_cost_ledger' AND COLUMN_NAME = 'person_id') THEN
    ALTER TABLE project_cost_ledger ADD COLUMN person_id BIGINT NULL COMMENT '工费归属人员 ID';
  END IF;
  IF v_revision_exists = 0 THEN
    CREATE TABLE project_cost_revision (
      id BIGINT NOT NULL AUTO_INCREMENT COMMENT 'ID',
      ledger_id BIGINT NOT NULL COMMENT '成本流水 ID',
      revision_key VARCHAR(100) NOT NULL COMMENT '修订幂等键',
      before_amount DECIMAL(18,2) NOT NULL COMMENT '修订前有效金额',
      after_amount DECIMAL(18,2) NOT NULL COMMENT '修订后有效金额',
      reason VARCHAR(500) NOT NULL COMMENT '修订原因',
      creator VARCHAR(64) NULL COMMENT '创建者',
      updater VARCHAR(64) NULL COMMENT '更新者',
      create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
      update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
      deleted BIT(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
      tenant_id BIGINT NOT NULL DEFAULT 0 COMMENT '租户编号',
      PRIMARY KEY (id),
      UNIQUE KEY uk_cost_revision_key (tenant_id, revision_key),
      KEY idx_cost_revision_ledger (tenant_id, ledger_id, id)
    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='项目成本修订历史';
  END IF;
  DROP TEMPORARY TABLE ph2_cost_expected_column;
  SELECT RELEASE_LOCK('project_phase2_cost_foundation_20260922') INTO v_release;
  SET v_lock = 0;
  SELECT 'PH2-001 成本基础迁移成功，原业务数据未修改' AS result;
END$$
DELIMITER ;
CALL project_phase2_cost_foundation_20260922();
DROP PROCEDURE IF EXISTS project_phase2_cost_foundation_20260922;
