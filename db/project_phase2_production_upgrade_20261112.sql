-- PH2-002：从已核对的一期线上结构升级到二期。目标：ruoyi-vue-pro / MySQL 8.4。
-- 使用 mysql 客户端以批处理执行；禁止 --force。执行前完整备份并暂停应用及库存写入。
-- 本文件不清库，不写本机租户授权，不生成虚构的历史批次或成本。
-- 任一步报错请停止发布；MySQL DDL 已完成部分不会随 DML 回滚，不可整文件盲目重跑。
SET NAMES utf8mb4;
SET SESSION lock_wait_timeout = 15;
SET SESSION innodb_lock_wait_timeout = 15;
SET @ph2_prod_target_ok = COALESCE(DATABASE(), '') = 'ruoyi-vue-pro'
  AND VERSION() REGEXP '^8[.]4[.]' AND @@lower_case_table_names = 0;
SET @ph2_prod_lock = IF(@ph2_prod_target_ok, GET_LOCK('zxjx_ph2_prod_upgrade_20261112', 0), 0);
SELECT DATABASE() AS selected_database, VERSION() AS mysql_version,
       CASE WHEN NOT @ph2_prod_target_ok THEN '已停止：请核对目标库、MySQL 8.4 及表名大小写'
            WHEN COALESCE(@ph2_prod_lock,0) <> 1 THEN '已停止：另一个升级会话占用命名锁'
            ELSE '开始检查一期结构与历史数据' END AS result;
SET @ph2_prod_guard = IF(@ph2_prod_target_ok AND @ph2_prod_lock=1, 'DO 0', NULL);
PREPARE zxjx_ph2_prod_begin FROM @ph2_prod_guard;
EXECUTE zxjx_ph2_prod_begin;
DEALLOCATE PREPARE zxjx_ph2_prod_begin;
DROP PROCEDURE IF EXISTS zxjx_ph2_prod_guard_20261112;
DELIMITER $
CREATE PROCEDURE zxjx_ph2_prod_guard_20261112()
SQL SECURITY INVOKER
BEGIN
  IF (SELECT COUNT(*) FROM information_schema.TABLES
        WHERE TABLE_SCHEMA=DATABASE() AND LEFT(TABLE_NAME,8)='project_') <> 64
    OR (SELECT COUNT(*) FROM information_schema.TABLES
        WHERE TABLE_SCHEMA=DATABASE() AND TABLE_TYPE='BASE TABLE' AND ENGINE='InnoDB' AND TABLE_NAME IN (
            'project_acceptance_application', 'project_acceptance_record', 'project_ai_analysis_result', 'project_ai_analysis_task',
            'project_ai_feedback', 'project_ai_qwen_credential', 'project_ai_rule_def', 'project_attachment_record',
            'project_base', 'project_contract', 'project_cost_apply', 'project_cost_ledger',
            'project_custom_index', 'project_delivery_signoff', 'project_dispatch_history', 'project_field_def',
            'project_field_permission', 'project_form_def', 'project_form_field_def', 'project_form_group_def',
            'project_list_column_def', 'project_list_view_def', 'project_material', 'project_material_requisition',
            'project_material_requisition_item', 'project_object_def', 'project_operation_log', 'project_outsourcing_command_dedup',
            'project_outsourcing_issue', 'project_outsourcing_issue_item', 'project_outsourcing_order', 'project_outsourcing_order_item',
            'project_outsourcing_output_cost_allocation', 'project_outsourcing_receipt', 'project_outsourcing_receipt_consumption_mapping', 'project_outsourcing_receipt_item',
            'project_outsourcing_reconciliation', 'project_outsourcing_reconciliation_cancel_snapshot', 'project_outsourcing_reconciliation_charge', 'project_outsourcing_reconciliation_loss',
            'project_outsourcing_vendor', 'project_outsourcing_virtual_outflow_allocation', 'project_plan_approval', 'project_plan_purchase_item',
            'project_print_template', 'project_process_handover_review', 'project_process_task', 'project_process_template',
            'project_process_template_item', 'project_product_inbound', 'project_product_inbound_item', 'project_product_outbound',
            'project_product_outbound_item', 'project_progress_record', 'project_purchase_inbound', 'project_purchase_inbound_item',
            'project_receipt_record', 'project_revised_flow_migration_result', 'project_rework_record', 'project_stock_balance',
            'project_stock_ledger', 'project_technical_prepare', 'project_warranty_case', 'project_work_report'
        )) <> 64 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '二期升级已停止：项目表不符合已核对的一期基线或已部分升级';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND (
      (TABLE_NAME='project_base' AND COLUMN_NAME='plan_finish_date' AND COLUMN_TYPE='date') OR
      (TABLE_NAME='project_plan_purchase_item' AND COLUMN_NAME='unit_price' AND COLUMN_TYPE='decimal(18,2)' AND IS_NULLABLE='NO') OR
      (TABLE_NAME='project_cost_apply' AND COLUMN_NAME='applicant_dept_id' AND COLUMN_TYPE='bigint' AND IS_NULLABLE='NO') OR
      (TABLE_NAME='project_material_requisition' AND COLUMN_NAME='applicant_dept_id' AND COLUMN_TYPE='bigint' AND IS_NULLABLE='NO') OR
      (TABLE_NAME IN ('project_stock_balance','project_stock_ledger','project_product_inbound','project_product_outbound')
        AND COLUMN_NAME='warehouse_code' AND COLUMN_TYPE='varchar(64)' AND BINARY COLUMN_DEFAULT=BINARY 'default')
    )) <> 8 OR EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND (
      (TABLE_NAME='project_base' AND COLUMN_NAME='customer_id') OR
      (TABLE_NAME='project_cost_ledger' AND COLUMN_NAME IN ('source_document_id','person_id')) OR
      (TABLE_NAME='project_outsourcing_order' AND COLUMN_NAME='virtual_flow') OR
      (TABLE_NAME IN ('project_purchase_inbound_item','project_material_requisition_item','project_product_inbound_item','project_product_outbound_item')
        AND COLUMN_NAME='warehouse_id')
    )) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '二期升级已停止：字段与一期基线不一致，请核对是否已部分迁移';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
      AND IS_NULLABLE='YES' AND COLUMN_DEFAULT IS NULL
      AND ((CHARACTER_SET_NAME='utf8mb3' AND COLLATION_NAME='utf8mb3_bin')
           OR (CHARACTER_SET_NAME='utf8mb4' AND COLLATION_NAME='utf8mb4_bin'))
      AND ((TABLE_NAME IN ('ACT_HI_DETAIL','ACT_HI_VARINST','ACT_RU_VARIABLE') AND COLUMN_NAME IN ('TEXT_','TEXT2_') AND COLUMN_TYPE='varchar(4000)')
        OR (TABLE_NAME IN ('ACT_HI_PROCINST','ACT_HI_TASKINST','ACT_RU_EXECUTION','ACT_RU_TASK') AND COLUMN_NAME='NAME_' AND COLUMN_TYPE='varchar(255)'))) <> 10 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '二期升级已停止：Flowable 文本列与预检不一致';
  END IF;
  IF EXISTS (SELECT 1 FROM project_stock_balance WHERE BINARY warehouse_code<>BINARY 'default')
    OR EXISTS (SELECT 1 FROM project_stock_ledger WHERE BINARY warehouse_code<>BINARY 'default' AND BINARY warehouse_code NOT LIKE BINARY 'outsourcing:%')
    OR EXISTS (SELECT 1 FROM project_product_inbound WHERE BINARY warehouse_code<>BINARY 'default')
    OR EXISTS (SELECT 1 FROM project_product_outbound WHERE BINARY warehouse_code<>BINARY 'default')
    OR EXISTS (SELECT 1 FROM project_outsourcing_issue_item
        WHERE BINARY source_warehouse_code<>BINARY 'default' AND BINARY source_warehouse_code NOT LIKE BINARY 'outsourcing:%')
    OR EXISTS (SELECT 1 FROM project_outsourcing_receipt_item
        WHERE (NULLIF(TRIM(target_warehouse_code),'') IS NULL AND target_stock_ledger_id IS NOT NULL)
           OR (NULLIF(TRIM(target_warehouse_code),'') IS NOT NULL AND BINARY target_warehouse_code<>BINARY 'default'
             AND BINARY target_warehouse_code NOT LIKE BINARY 'outsourcing:%')) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '二期升级已停止：发现未确认的旧仓编码或缺少实际入库仓';
  END IF;
  IF EXISTS (SELECT 1 FROM project_stock_ledger WHERE scope_changes IS NOT NULL
      AND CASE WHEN JSON_VALID(scope_changes) THEN JSON_TYPE(scope_changes) <> 'ARRAY' ELSE TRUE END) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '二期升级已停止：历史库存流水仓快照不是有效 JSON 数组';
  END IF;
  IF EXISTS (SELECT 1 FROM project_purchase_inbound_item i LEFT JOIN project_purchase_inbound h
      ON h.id=i.inbound_id AND h.tenant_id=i.tenant_id WHERE h.id IS NULL)
    OR EXISTS (SELECT 1 FROM project_material_requisition_item i LEFT JOIN project_material_requisition h
      ON h.id=i.requisition_id AND h.tenant_id=i.tenant_id WHERE h.id IS NULL)
    OR EXISTS (SELECT 1 FROM project_product_inbound_item i LEFT JOIN project_product_inbound h
      ON h.id=i.inbound_id AND h.tenant_id=i.tenant_id WHERE h.id IS NULL)
    OR EXISTS (SELECT 1 FROM project_product_outbound_item i LEFT JOIN project_product_outbound h
      ON h.id=i.outbound_id AND h.tenant_id=i.tenant_id WHERE h.id IS NULL)
    OR EXISTS (SELECT 1 FROM project_outsourcing_issue_item i
      LEFT JOIN project_outsourcing_issue h ON h.id=i.issue_id AND h.tenant_id=i.tenant_id
      LEFT JOIN project_outsourcing_order o ON o.id=h.order_id AND o.tenant_id=h.tenant_id
      WHERE o.id IS NULL AND NULLIF(TRIM(i.source_warehouse_code),'') IS NOT NULL)
    OR EXISTS (SELECT 1 FROM project_outsourcing_receipt_item i
      LEFT JOIN project_outsourcing_receipt h ON h.id=i.receipt_id AND h.tenant_id=i.tenant_id
      LEFT JOIN project_outsourcing_order o ON o.id=h.order_id AND o.tenant_id=h.tenant_id
      WHERE o.id IS NULL AND NULLIF(TRIM(i.target_warehouse_code),'') IS NOT NULL) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '二期升级已停止：仓库明细原单缺失或跨租户';
  END IF;
  IF EXISTS (SELECT 1 FROM project_stock_balance b LEFT JOIN project_material m
      ON m.id=b.material_id AND m.tenant_id=b.tenant_id
      WHERE b.deleted=b'0' AND (m.id IS NULL OR m.deleted<>b'0' OR b.project_id<>0
         OR b.current_qty<0 OR b.available_qty<0 OR b.available_qty>b.current_qty
         OR b.locked_qty<>b.current_qty-b.available_qty))
    OR EXISTS (SELECT 1 FROM project_material m LEFT JOIN (
        SELECT tenant_id,material_id,SUM(current_qty) AS current_qty,SUM(available_qty) AS available_qty
        FROM project_stock_balance WHERE deleted=b'0' GROUP BY tenant_id,material_id
      ) b ON b.tenant_id=m.tenant_id AND b.material_id=m.id
      WHERE m.deleted=b'0' AND (m.current_stock<>COALESCE(b.current_qty,0) OR m.available_stock<>COALESCE(b.available_qty,0))) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '二期升级已停止：历史库存余额及物料汇总不一致';
  END IF;
  IF (SELECT COUNT(*) FROM system_menu WHERE path='/project')<>1
    OR (SELECT COUNT(*) FROM system_menu WHERE BINARY path=BINARY '/project' AND parent_id=0 AND type=1 AND status=0 AND deleted=b'0')<>1
    OR (SELECT COUNT(*) FROM system_menu WHERE permission='project:base:query' AND type=2 AND status=0 AND deleted=b'0')<>1
    OR (SELECT COUNT(*) FROM system_menu WHERE component='project/planApproval/index' AND type=2 AND status=0 AND deleted=b'0')<>1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '二期升级已停止：项目根目录、项目档案或计划审批菜单基线不符';
  END IF;
  SELECT COUNT(*) AS positive_legacy_balance_rows
  FROM project_stock_balance WHERE deleted=b'0' AND current_qty>0;
  SELECT '一期结构及旧仓前置检查通过' AS result;
END$$
DELIMITER ;
CALL zxjx_ph2_prod_guard_20261112();
DROP PROCEDURE zxjx_ph2_prod_guard_20261112;

-- ===== 01 / 36 project_phase2_cost_foundation_migration_20260922.sql =====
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

-- ===== 02 / 36 project_phase2_customer_migration_20260922.sql =====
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

-- ===== 03 / 36 project_phase2_project_customer_migration_20260922.sql =====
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

-- ===== 04 / 36 project_phase2_template_plan_migration_20260923.sql =====
-- PH2-013：仅新增模板计划列。旧记录保留NULL，禁止虚构工费、数量或日期。
-- 执行前备份；不使用 --force。重复执行验证定义，不重写历史数据。
SET NAMES utf8mb4;
DELIMITER $$
DROP PROCEDURE IF EXISTS ph2_013_template_plan$$
CREATE PROCEDURE ph2_013_template_plan()
BEGIN
  DECLARE lock_ok INT DEFAULT 0;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    DO RELEASE_LOCK('zxjx_ph2_013_template_plan');
    RESIGNAL;
  END;
  SELECT GET_LOCK('zxjx_ph2_013_template_plan', 10) INTO lock_ok;
  IF lock_ok <> 1 OR lock_ok IS NULL THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='工序模板迁移失败：未取得迁移锁'; END IF;
  IF (SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='project_process_template_item') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='工序模板迁移失败：缺少模板明细表';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_process_template_item' AND column_name='initial_labor_amount' AND (LOWER(column_type)<>'decimal(18,2)' OR is_nullable<>'YES' OR column_default IS NOT NULL)) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='工序模板迁移失败：initial_labor_amount结构不兼容';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_process_template_item' AND column_name='target_qty' AND (LOWER(column_type)<>'decimal(18,4)' OR is_nullable<>'YES' OR column_default IS NOT NULL)) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='工序模板迁移失败：target_qty结构不兼容';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_process_template_item' AND column_name='plan_start_date' AND (LOWER(column_type)<>'date' OR is_nullable<>'YES' OR column_default IS NOT NULL)) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='工序模板迁移失败：plan_start_date结构不兼容';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_process_template_item' AND column_name='plan_finish_date' AND (LOWER(column_type)<>'date' OR is_nullable<>'YES' OR column_default IS NOT NULL)) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='工序模板迁移失败：plan_finish_date结构不兼容';
  END IF;
  IF NOT EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_process_template_item' AND column_name='initial_labor_amount') THEN
    ALTER TABLE project_process_template_item ADD COLUMN initial_labor_amount decimal(18,2) NULL COMMENT '整道工序初始总工费';
  END IF;
  IF NOT EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_process_template_item' AND column_name='target_qty') THEN
    ALTER TABLE project_process_template_item ADD COLUMN target_qty decimal(18,4) NULL COMMENT '目标产出数量';
  END IF;
  IF NOT EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_process_template_item' AND column_name='plan_start_date') THEN
    ALTER TABLE project_process_template_item ADD COLUMN plan_start_date date NULL COMMENT '计划开始日期';
  END IF;
  IF NOT EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_process_template_item' AND column_name='plan_finish_date') THEN
    ALTER TABLE project_process_template_item ADD COLUMN plan_finish_date date NULL COMMENT '计划结束日期';
  END IF;
  DO RELEASE_LOCK('zxjx_ph2_013_template_plan');
END$$
CALL ph2_013_template_plan()$$
DROP PROCEDURE ph2_013_template_plan$$
DELIMITER ;
SELECT 'PH2-013 模板计划字段迁移完成' AS result;

-- ===== 05 / 36 project_phase2_process_snapshot_migration_20260923.sql =====
-- PH2-014：仅新增工序快照列并核验既有计划列。旧记录保留NULL，禁止虚构工费、数量或日期。
-- 执行前备份；不使用 --force。重复执行验证定义，不重写历史数据。
SET NAMES utf8mb4;
DELIMITER $$
DROP PROCEDURE IF EXISTS ph2_014_process_snapshot$$
CREATE PROCEDURE ph2_014_process_snapshot()
BEGIN
  DECLARE lock_ok INT DEFAULT 0;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    DO RELEASE_LOCK('zxjx_ph2_014_process_snapshot');
    RESIGNAL;
  END;
  SELECT GET_LOCK('zxjx_ph2_014_process_snapshot', 10) INTO lock_ok;
  IF lock_ok <> 1 OR lock_ok IS NULL THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='工序快照迁移失败：未取得迁移锁'; END IF;
  IF (SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='project_process_task') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='工序快照迁移失败：缺少工序任务表';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_process_task' AND column_name='initial_labor_amount' AND (LOWER(column_type)<>'decimal(18,2)' OR is_nullable<>'YES' OR column_default IS NOT NULL)) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='工序快照迁移失败：initial_labor_amount结构不兼容';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_process_task' AND column_name='target_qty' AND (LOWER(column_type)<>'decimal(18,4)' OR is_nullable<>'YES' OR column_default IS NOT NULL)) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='工序快照迁移失败：target_qty结构不兼容';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_process_task' AND column_name='plan_start_date' AND (LOWER(column_type)<>'date' OR is_nullable<>'YES' OR column_default IS NOT NULL)) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='工序快照迁移失败：plan_start_date结构不兼容';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_process_task' AND column_name='plan_finish_date' AND (LOWER(column_type)<>'date' OR is_nullable<>'YES' OR column_default IS NOT NULL)) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='工序快照迁移失败：plan_finish_date结构不兼容';
  END IF;
  IF NOT EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_process_task' AND column_name='initial_labor_amount') THEN
    ALTER TABLE project_process_task ADD COLUMN initial_labor_amount decimal(18,2) NULL COMMENT '整道工序初始总工费';
  END IF;
  IF NOT EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_process_task' AND column_name='target_qty') THEN
    ALTER TABLE project_process_task ADD COLUMN target_qty decimal(18,4) NULL COMMENT '目标产出数量';
  END IF;
  IF NOT EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_process_task' AND column_name='plan_start_date') THEN
    ALTER TABLE project_process_task ADD COLUMN plan_start_date date NULL COMMENT '计划开始日期';
  END IF;
  IF NOT EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_process_task' AND column_name='plan_finish_date') THEN
    ALTER TABLE project_process_task ADD COLUMN plan_finish_date date NULL COMMENT '计划结束日期';
  END IF;
  DO RELEASE_LOCK('zxjx_ph2_014_process_snapshot');
END$$
CALL ph2_014_process_snapshot()$$
DROP PROCEDURE ph2_014_process_snapshot$$
DELIMITER ;
SELECT 'PH2-014 工序快照字段迁移完成' AS result;

-- ===== 06 / 36 project_phase2_repair_labor_migration_20260923.sql =====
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

-- ===== 07 / 36 project_phase2_outsourcing_virtual_migration_20260923.sql =====
-- PH2-039：历史单只读，新单由服务端明确写入virtual_flow=1；不迁移库存或成本。
SET NAMES utf8mb4;
DELIMITER $$
DROP PROCEDURE IF EXISTS ph2_039_virtual_flow$$
CREATE PROCEDURE ph2_039_virtual_flow()
BEGIN
  DECLARE lock_ok INT DEFAULT 0;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    DO RELEASE_LOCK('zxjx_ph2_039_virtual_flow');
    RESIGNAL;
  END;
  SELECT GET_LOCK('zxjx_ph2_039_virtual_flow', 10) INTO lock_ok;
  IF lock_ok <> 1 OR lock_ok IS NULL THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='外协虚拟收发迁移失败：未取得迁移锁'; END IF;
  IF (SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name IN ('project_outsourcing_order','project_outsourcing_issue_item')) <> 2 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='外协虚拟收发迁移失败：缺少订单或发出明细表';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_order' AND column_name='virtual_flow' AND (data_type<>'bit' OR column_type<>'bit(1)' OR is_nullable<>'NO' OR column_default IS NULL OR column_default<>"b'0'")) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='外协虚拟收发迁移失败：virtual_flow结构不兼容';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_issue_item' AND column_name='source_warehouse_code' AND column_type='varchar(64)') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='外协虚拟收发迁移失败：原仓库字段结构不兼容';
  END IF;
  IF NOT EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_order' AND column_name='virtual_flow') THEN
    ALTER TABLE project_outsourcing_order ADD COLUMN virtual_flow BIT(1) NOT NULL DEFAULT b'0' COMMENT '新虚拟维修流程；历史单只读';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_issue_item' AND column_name='source_warehouse_code' AND is_nullable='NO') THEN
    ALTER TABLE project_outsourcing_issue_item MODIFY COLUMN source_warehouse_code VARCHAR(64) NULL COMMENT '历史来源仓库；新虚拟发出不填写';
  END IF;
  DO RELEASE_LOCK('zxjx_ph2_039_virtual_flow');
END$$
CALL ph2_039_virtual_flow()$$
DROP PROCEDURE ph2_039_virtual_flow$$
DELIMITER ;
SELECT 'PH2-039 外协虚拟维修字段迁移完成' AS result;

-- ===== 08 / 36 project_phase2_company_cost_migration_20260924.sql =====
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

-- ===== 09 / 36 project_phase2_freight_migration_20260924.sql =====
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

-- ===== 10 / 36 project_phase2_outsourcing_product_migration_20260924.sql =====
-- PH2-039/040：产品来自项目；旧物料快照保留，不回写历史库存、成本或产品。
SET NAMES utf8mb4;
DELIMITER $$
DROP PROCEDURE IF EXISTS ph2_039_project_product$$
CREATE PROCEDURE ph2_039_project_product()
BEGIN
  DECLARE lock_ok INT DEFAULT 0;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    DO RELEASE_LOCK('zxjx_ph2_039_project_product');
    RESIGNAL;
  END;
  SELECT GET_LOCK('zxjx_ph2_039_project_product', 10) INTO lock_ok;
  IF lock_ok <> 1 OR lock_ok IS NULL THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='外协项目产品迁移失败：未取得迁移锁'; END IF;
  IF (SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name IN ('project_outsourcing_order','project_outsourcing_order_item','project_outsourcing_issue_item','project_outsourcing_receipt_item')) <> 4 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='外协项目产品迁移失败：缺少订单或收发明细表';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_order_item' AND column_name='material_id' AND data_type='bigint' AND column_type NOT LIKE '%unsigned%' AND extra='') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='外协项目产品迁移失败：order_item.material_id结构不兼容';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_order_item' AND column_name='material_code_snapshot' AND column_type='varchar(64)' AND extra='') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='外协项目产品迁移失败：order_item.material_code_snapshot结构不兼容';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_order_item' AND column_name='material_name_snapshot' AND column_type='varchar(200)' AND extra='') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='外协项目产品迁移失败：order_item.material_name_snapshot结构不兼容';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_order_item' AND column_name='unit_snapshot' AND column_type='varchar(32)' AND extra='') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='外协项目产品迁移失败：order_item.unit_snapshot结构不兼容';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_issue_item' AND column_name='material_id' AND data_type='bigint' AND column_type NOT LIKE '%unsigned%' AND extra='') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='外协项目产品迁移失败：issue_item.material_id结构不兼容';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_issue_item' AND column_name='material_code_snapshot' AND column_type='varchar(64)' AND extra='') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='外协项目产品迁移失败：issue_item.material_code_snapshot结构不兼容';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_issue_item' AND column_name='material_name_snapshot' AND column_type='varchar(200)' AND extra='') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='外协项目产品迁移失败：issue_item.material_name_snapshot结构不兼容';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_issue_item' AND column_name='unit_snapshot' AND column_type='varchar(32)' AND extra='') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='外协项目产品迁移失败：issue_item.unit_snapshot结构不兼容';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_receipt_item' AND column_name='material_id' AND data_type='bigint' AND column_type NOT LIKE '%unsigned%' AND extra='') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='外协项目产品迁移失败：receipt_item.material_id结构不兼容';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_receipt_item' AND column_name='material_code_snapshot' AND column_type='varchar(64)' AND extra='') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='外协项目产品迁移失败：receipt_item.material_code_snapshot结构不兼容';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_receipt_item' AND column_name='material_name_snapshot' AND column_type='varchar(200)' AND extra='') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='外协项目产品迁移失败：receipt_item.material_name_snapshot结构不兼容';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_receipt_item' AND column_name='unit_snapshot' AND column_type='varchar(32)' AND extra='') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='外协项目产品迁移失败：receipt_item.unit_snapshot结构不兼容';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_order' AND column_name='product_name_snapshot' AND (column_type<>'varchar(200)' OR is_nullable<>'YES' OR column_default IS NOT NULL OR extra<>'')) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='外协项目产品迁移失败：product_name_snapshot结构不兼容';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_order' AND column_name='product_qty_snapshot' AND (column_type<>'decimal(18,4)' OR is_nullable<>'YES' OR column_default IS NOT NULL OR extra<>'')) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='外协项目产品迁移失败：product_qty_snapshot结构不兼容';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_order' AND column_name='product_unit_snapshot' AND (column_type<>'varchar(32)' OR is_nullable<>'YES' OR column_default IS NOT NULL OR extra<>'')) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='外协项目产品迁移失败：product_unit_snapshot结构不兼容';
  END IF;
  IF NOT EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_order' AND column_name='product_name_snapshot') THEN
    ALTER TABLE project_outsourcing_order ADD COLUMN product_name_snapshot VARCHAR(200) NULL COMMENT '关联项目产品快照；历史单不回填';
  END IF;
  IF NOT EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_order' AND column_name='product_qty_snapshot') THEN
    ALTER TABLE project_outsourcing_order ADD COLUMN product_qty_snapshot DECIMAL(18,4) NULL COMMENT '关联项目产品快照；历史单不回填';
  END IF;
  IF NOT EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_order' AND column_name='product_unit_snapshot') THEN
    ALTER TABLE project_outsourcing_order ADD COLUMN product_unit_snapshot VARCHAR(32) NULL COMMENT '关联项目产品快照；历史单不回填';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_order_item' AND column_name='material_id' AND is_nullable='NO') THEN
    ALTER TABLE project_outsourcing_order_item MODIFY COLUMN material_id BIGINT NULL COMMENT '历史快照保留；项目产品不要求物料档案';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_order_item' AND column_name='material_code_snapshot' AND is_nullable='NO') THEN
    ALTER TABLE project_outsourcing_order_item MODIFY COLUMN material_code_snapshot VARCHAR(64) NULL COMMENT '历史快照保留；项目产品不要求物料档案';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_order_item' AND column_name='material_name_snapshot' AND is_nullable='NO') THEN
    ALTER TABLE project_outsourcing_order_item MODIFY COLUMN material_name_snapshot VARCHAR(200) NULL COMMENT '历史快照保留；项目产品不要求物料档案';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_order_item' AND column_name='unit_snapshot' AND is_nullable='NO') THEN
    ALTER TABLE project_outsourcing_order_item MODIFY COLUMN unit_snapshot VARCHAR(32) NULL COMMENT '历史快照保留；项目产品不要求物料档案';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_issue_item' AND column_name='material_id' AND is_nullable='NO') THEN
    ALTER TABLE project_outsourcing_issue_item MODIFY COLUMN material_id BIGINT NULL COMMENT '历史快照保留；项目产品不要求物料档案';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_issue_item' AND column_name='material_code_snapshot' AND is_nullable='NO') THEN
    ALTER TABLE project_outsourcing_issue_item MODIFY COLUMN material_code_snapshot VARCHAR(64) NULL COMMENT '历史快照保留；项目产品不要求物料档案';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_issue_item' AND column_name='material_name_snapshot' AND is_nullable='NO') THEN
    ALTER TABLE project_outsourcing_issue_item MODIFY COLUMN material_name_snapshot VARCHAR(200) NULL COMMENT '历史快照保留；项目产品不要求物料档案';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_issue_item' AND column_name='unit_snapshot' AND is_nullable='NO') THEN
    ALTER TABLE project_outsourcing_issue_item MODIFY COLUMN unit_snapshot VARCHAR(32) NULL COMMENT '历史快照保留；项目产品不要求物料档案';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_receipt_item' AND column_name='material_id' AND is_nullable='NO') THEN
    ALTER TABLE project_outsourcing_receipt_item MODIFY COLUMN material_id BIGINT NULL COMMENT '历史快照保留；项目产品不要求物料档案';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_receipt_item' AND column_name='material_code_snapshot' AND is_nullable='NO') THEN
    ALTER TABLE project_outsourcing_receipt_item MODIFY COLUMN material_code_snapshot VARCHAR(64) NULL COMMENT '历史快照保留；项目产品不要求物料档案';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_receipt_item' AND column_name='material_name_snapshot' AND is_nullable='NO') THEN
    ALTER TABLE project_outsourcing_receipt_item MODIFY COLUMN material_name_snapshot VARCHAR(200) NULL COMMENT '历史快照保留；项目产品不要求物料档案';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_receipt_item' AND column_name='unit_snapshot' AND is_nullable='NO') THEN
    ALTER TABLE project_outsourcing_receipt_item MODIFY COLUMN unit_snapshot VARCHAR(32) NULL COMMENT '历史快照保留；项目产品不要求物料档案';
  END IF;
  DO RELEASE_LOCK('zxjx_ph2_039_project_product');
END$$
CALL ph2_039_project_product()$$
DROP PROCEDURE ph2_039_project_product$$
DELIMITER ;
SELECT 'PH2-039/040 外协项目产品迁移完成' AS result;

-- ===== 11 / 36 project_phase2_quantity_report_migration_20260924.sql =====
-- PH2-016：新报工只要求数量；允许工时及补充工作内容为空，历史值保持原样。
SET NAMES utf8mb4;
DELIMITER $$
DROP PROCEDURE IF EXISTS ph2_016_quantity_report$$
CREATE PROCEDURE ph2_016_quantity_report()
BEGIN
  DECLARE lock_ok INT DEFAULT 0;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    DO RELEASE_LOCK('zxjx_ph2_016_quantity_report');
    RESIGNAL;
  END;
  SELECT GET_LOCK('zxjx_ph2_016_quantity_report', 10) INTO lock_ok;
  IF lock_ok <> 1 OR lock_ok IS NULL THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='数量报工迁移失败：未取得迁移锁'; END IF;
  IF (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE()
      AND table_name='project_work_report' AND ((column_name='work_hours' AND LOWER(column_type)='decimal(10,4)')
      OR (column_name='report_content' AND LOWER(column_type)='varchar(1000)')) AND column_default IS NULL) <> 2 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='数量报工迁移失败：工时或工作内容列缺失或结构不兼容';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_work_report'
      AND column_name IN ('work_hours','report_content') AND is_nullable='NO') THEN
    ALTER TABLE project_work_report
      MODIFY COLUMN work_hours DECIMAL(10,4) NULL COMMENT '工时',
      MODIFY COLUMN report_content VARCHAR(1000) NULL COMMENT '工作内容';
  END IF;
  DO RELEASE_LOCK('zxjx_ph2_016_quantity_report');
END$$
CALL ph2_016_quantity_report()$$
DROP PROCEDURE ph2_016_quantity_report$$
DELIMITER ;
SELECT 'PH2-016 数量报工迁移完成，历史值未改写' AS result;

-- ===== 12 / 36 project_phase2_purchase_owner_migration_20261008.sql =====
-- PH2-025：仅增加采购明细显式归属，不推断或回填历史值。
-- 指定数据库运行；禁止 --force。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS project_phase2_purchase_owner_20261008;
DELIMITER $$
CREATE PROCEDURE project_phase2_purchase_owner_20261008()
BEGIN
  DECLARE v_lock INT DEFAULT 0;
  DECLARE v_release INT;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    IF v_lock = 1 THEN
      SELECT RELEASE_LOCK('project_phase2_purchase_owner_20261008') INTO v_release;
    END IF;
    RESIGNAL;
  END;
  IF DATABASE() IS NULL THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '采购归属迁移失败：未选择数据库';
  END IF;
  SELECT GET_LOCK('project_phase2_purchase_owner_20261008', 0) INTO v_lock;
  IF v_lock IS NULL OR v_lock <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '采购归属迁移失败：已有迁移正在执行';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLES WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_plan_purchase_item' AND TABLE_TYPE = 'BASE TABLE' AND ENGINE = 'InnoDB') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '采购归属迁移失败：采购明细前置表缺失';
  END IF;
  IF EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_plan_purchase_item' AND COLUMN_NAME = 'owner_type'
      AND (COLUMN_TYPE <> 'varchar(16)' OR IS_NULLABLE <> 'YES' OR COLUMN_DEFAULT IS NOT NULL OR EXTRA <> '')) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '采购归属迁移失败：已有归属列结构不符合约定';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_plan_purchase_item' AND COLUMN_NAME = 'owner_type') THEN
    ALTER TABLE project_plan_purchase_item ADD COLUMN owner_type VARCHAR(16) NULL COMMENT '采购归属 PROJECT/COMPANY，历史记录不回填';
  END IF;
  SELECT RELEASE_LOCK('project_phase2_purchase_owner_20261008') INTO v_release;
  SET v_lock = 0;
END$$
DELIMITER ;
CALL project_phase2_purchase_owner_20261008();
DROP PROCEDURE project_phase2_purchase_owner_20261008;
SELECT '采购归属结构核对完成；未回填历史数据' AS result;

-- ===== 13 / 36 project_phase2_purchase_unpriced_migration_20261008.sql =====
-- PH2-026：申请阶段未定价，仅放宽空值，不变更精度或历史价格。
-- 指定数据库运行；禁止 --force。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS project_phase2_purchase_unpriced_20261008;
DELIMITER $$
CREATE PROCEDURE project_phase2_purchase_unpriced_20261008()
BEGIN
  DECLARE v_lock INT DEFAULT 0;
  DECLARE v_release INT;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    IF v_lock = 1 THEN
      SELECT RELEASE_LOCK('project_phase2_purchase_unpriced_20261008') INTO v_release;
    END IF;
    RESIGNAL;
  END;
  IF DATABASE() IS NULL THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '采购禁价迁移失败：未选择数据库';
  END IF;
  SELECT GET_LOCK('project_phase2_purchase_unpriced_20261008', 0) INTO v_lock;
  IF v_lock IS NULL OR v_lock <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '采购禁价迁移失败：已有迁移正在执行';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='project_plan_purchase_item' AND TABLE_TYPE='BASE TABLE' AND ENGINE='InnoDB') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '采购禁价迁移失败：采购明细前置表缺失';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='project_plan_purchase_item' AND COLUMN_NAME='unit_price'
      AND COLUMN_TYPE='decimal(18,2)' AND COLUMN_DEFAULT IS NULL AND EXTRA='' AND COLUMN_COMMENT='') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '采购禁价迁移失败：单价列结构不符合约定';
  END IF;
  IF EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='project_plan_purchase_item' AND COLUMN_NAME='unit_price' AND IS_NULLABLE='NO') THEN
    ALTER TABLE project_plan_purchase_item MODIFY COLUMN unit_price DECIMAL(18,2) NULL;
  END IF;
  SELECT RELEASE_LOCK('project_phase2_purchase_unpriced_20261008') INTO v_release;
  SET v_lock=0;
END$$
DELIMITER ;
CALL project_phase2_purchase_unpriced_20261008();
DROP PROCEDURE project_phase2_purchase_unpriced_20261008;
SELECT '采购单价允许为空；精度和历史价格保持不变' AS result;

-- ===== 14 / 36 project_phase2_rework_labor_migration_20261008.sql =====
-- PH2-023：仅增加返工工费日期及修订日期审计，不回填历史业务值。
-- 指定数据库运行；禁止 --force。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS project_phase2_rework_labor_20261008;
DELIMITER $$
CREATE PROCEDURE project_phase2_rework_labor_20261008()
BEGIN
  DECLARE v_lock INT DEFAULT 0;
  DECLARE v_release INT;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    IF v_lock = 1 THEN
      SELECT RELEASE_LOCK('project_phase2_rework_labor_20261008') INTO v_release;
    END IF;
    RESIGNAL;
  END;
  IF DATABASE() IS NULL THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '返工工费迁移失败：未选择数据库';
  END IF;
  SELECT GET_LOCK('project_phase2_rework_labor_20261008', 0) INTO v_lock;
  IF v_lock IS NULL OR v_lock <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '返工工费迁移失败：已有迁移正在执行';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME IN ('project_rework_record', 'project_cost_revision')
      AND TABLE_TYPE = 'BASE TABLE' AND ENGINE = 'InnoDB') <> 2 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '返工工费迁移失败：返工或成本修订前置表缺失';
  END IF;
  IF EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
      AND ((TABLE_NAME = 'project_rework_record' AND COLUMN_NAME = 'fee_date')
        OR (TABLE_NAME = 'project_cost_revision' AND COLUMN_NAME IN ('before_occur_date','after_occur_date')))
      AND (COLUMN_TYPE <> 'date' OR IS_NULLABLE <> 'YES' OR COLUMN_DEFAULT IS NOT NULL OR EXTRA <> '')) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '返工工费迁移失败：已有日期列结构不符合约定';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_rework_record' AND COLUMN_NAME = 'fee_date') THEN
    ALTER TABLE project_rework_record ADD COLUMN fee_date DATE NULL COMMENT '返工工费日期，历史记录不回填';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_cost_revision' AND COLUMN_NAME = 'before_occur_date') THEN
    ALTER TABLE project_cost_revision ADD COLUMN before_occur_date DATE NULL COMMENT '更正前工费日期';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_cost_revision' AND COLUMN_NAME = 'after_occur_date') THEN
    ALTER TABLE project_cost_revision ADD COLUMN after_occur_date DATE NULL COMMENT '更正后工费日期';
  END IF;
  SELECT RELEASE_LOCK('project_phase2_rework_labor_20261008') INTO v_release;
  SET v_lock = 0;
END$$
DELIMITER ;
CALL project_phase2_rework_labor_20261008();
DROP PROCEDURE project_phase2_rework_labor_20261008;
SELECT '返工工费日期结构核对完成；未回填历史数据' AS result;

-- ===== 15 / 36 project_phase2_return_date_migration_20261010.sql =====
-- PH2-074：项目选填回厂日期；指定数据库执行，禁止 --force。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS project_phase2_return_date_20261010;
DELIMITER $$
CREATE PROCEDURE project_phase2_return_date_20261010()
BEGIN
  IF DATABASE() IS NULL OR NOT EXISTS (SELECT 1 FROM information_schema.TABLES
      WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'project_base' AND TABLE_TYPE = 'BASE TABLE') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '回厂日期迁移失败：未选择数据库或项目表不存在';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_base' AND COLUMN_NAME = 'return_to_factory_date') THEN
    ALTER TABLE project_base ADD COLUMN return_to_factory_date DATE NULL COMMENT '回厂日期';
  ELSEIF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_base' AND COLUMN_NAME = 'return_to_factory_date'
      AND DATA_TYPE = 'date' AND IS_NULLABLE = 'YES' AND COLUMN_DEFAULT IS NULL AND EXTRA = '') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '回厂日期迁移失败：已有字段结构不符合可空日期要求';
  END IF;
END$$
DELIMITER ;
CALL project_phase2_return_date_20261010();
DROP PROCEDURE project_phase2_return_date_20261010;

-- ===== 16 / 36 project_process_labor_migration_20261020.sql =====
-- PH2-018：追加工费事实；不回填、不改写历史。先完整备份，禁止--force。
-- 缺前置或现表不兼容立即中文SIGNAL；不得用本脚本自动修复旧表。
-- MySQL DDL隐式提交，失败保留现场，确认已生效结构/依赖后重跑；不自动删表回退。
SET NAMES utf8mb4;
DELIMITER $$
DROP PROCEDURE IF EXISTS ph2_018_process_labor$$
CREATE PROCEDURE ph2_018_process_labor()
BEGIN
  DECLARE lock_ok INT DEFAULT 0;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    IF lock_ok = 1 THEN DO RELEASE_LOCK('zxjx_ph2_018_process_labor'); END IF;
    RESIGNAL;
  END;
  SELECT GET_LOCK('zxjx_ph2_018_process_labor', 10) INTO lock_ok;
  IF lock_ok <> 1 OR lock_ok IS NULL THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='工序工费迁移失败：未取得迁移锁';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='project_base' AND table_type='BASE TABLE' AND engine='InnoDB') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='工序工费迁移失败：前置表project_base缺失或引擎不兼容';
  END IF;
  IF EXISTS(SELECT 1 FROM (SELECT 'id' AS field_name, 'bigint' AS expected_type, 'NO' AS expected_null UNION ALL SELECT 'tenant_id' AS field_name, 'bigint' AS expected_type, 'NO' AS expected_null) expected
    LEFT JOIN information_schema.columns actual ON actual.table_schema=DATABASE() AND actual.table_name='project_base' AND actual.column_name=expected.field_name
    WHERE actual.column_name IS NULL OR LOWER(actual.column_type)<>expected.expected_type OR actual.is_nullable<>expected.expected_null) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='工序工费迁移失败：project_base前置字段不兼容';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='project_process_task' AND table_type='BASE TABLE' AND engine='InnoDB') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='工序工费迁移失败：前置表project_process_task缺失或引擎不兼容';
  END IF;
  IF EXISTS(SELECT 1 FROM (SELECT 'id' AS field_name, 'bigint' AS expected_type, 'NO' AS expected_null UNION ALL SELECT 'project_id' AS field_name, 'bigint' AS expected_type, 'NO' AS expected_null UNION ALL SELECT 'initial_labor_amount' AS field_name, 'decimal(18,2)' AS expected_type, 'YES' AS expected_null UNION ALL SELECT 'owner_dept_id' AS field_name, 'bigint' AS expected_type, 'YES' AS expected_null UNION ALL SELECT 'owner_user_id' AS field_name, 'bigint' AS expected_type, 'YES' AS expected_null UNION ALL SELECT 'start_time' AS field_name, 'datetime' AS expected_type, 'YES' AS expected_null UNION ALL SELECT 'tenant_id' AS field_name, 'bigint' AS expected_type, 'NO' AS expected_null) expected
    LEFT JOIN information_schema.columns actual ON actual.table_schema=DATABASE() AND actual.table_name='project_process_task' AND actual.column_name=expected.field_name
    WHERE actual.column_name IS NULL OR LOWER(actual.column_type)<>expected.expected_type OR actual.is_nullable<>expected.expected_null) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='工序工费迁移失败：project_process_task前置字段不兼容';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='project_cost_ledger' AND table_type='BASE TABLE' AND engine='InnoDB') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='工序工费迁移失败：前置表project_cost_ledger缺失或引擎不兼容';
  END IF;
  IF EXISTS(SELECT 1 FROM (SELECT 'id' AS field_name, 'bigint' AS expected_type, 'NO' AS expected_null UNION ALL SELECT 'source_type' AS field_name, 'varchar(50)' AS expected_type, 'NO' AS expected_null UNION ALL SELECT 'source_id' AS field_name, 'bigint' AS expected_type, 'NO' AS expected_null UNION ALL SELECT 'source_document_id' AS field_name, 'bigint' AS expected_type, 'YES' AS expected_null UNION ALL SELECT 'person_id' AS field_name, 'bigint' AS expected_type, 'YES' AS expected_null UNION ALL SELECT 'amount' AS field_name, 'decimal(18,2)' AS expected_type, 'NO' AS expected_null UNION ALL SELECT 'occur_date' AS field_name, 'date' AS expected_type, 'NO' AS expected_null UNION ALL SELECT 'idempotency_key' AS field_name, 'varchar(100)' AS expected_type, 'YES' AS expected_null UNION ALL SELECT 'tenant_id' AS field_name, 'bigint' AS expected_type, 'NO' AS expected_null) expected
    LEFT JOIN information_schema.columns actual ON actual.table_schema=DATABASE() AND actual.table_name='project_cost_ledger' AND actual.column_name=expected.field_name
    WHERE actual.column_name IS NULL OR LOWER(actual.column_type)<>expected.expected_type OR actual.is_nullable<>expected.expected_null) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='工序工费迁移失败：project_cost_ledger前置字段不兼容';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='project_operation_log' AND table_type='BASE TABLE' AND engine='InnoDB') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='工序工费迁移失败：前置表project_operation_log缺失或引擎不兼容';
  END IF;
  IF EXISTS(SELECT 1 FROM (SELECT 'id' AS field_name, 'bigint' AS expected_type, 'NO' AS expected_null UNION ALL SELECT 'project_id' AS field_name, 'bigint' AS expected_type, 'YES' AS expected_null UNION ALL SELECT 'object_code' AS field_name, 'varchar(64)' AS expected_type, 'NO' AS expected_null UNION ALL SELECT 'biz_id' AS field_name, 'bigint' AS expected_type, 'NO' AS expected_null UNION ALL SELECT 'before_snapshot' AS field_name, 'json' AS expected_type, 'YES' AS expected_null UNION ALL SELECT 'after_snapshot' AS field_name, 'json' AS expected_type, 'YES' AS expected_null UNION ALL SELECT 'tenant_id' AS field_name, 'bigint' AS expected_type, 'NO' AS expected_null) expected
    LEFT JOIN information_schema.columns actual ON actual.table_schema=DATABASE() AND actual.table_name='project_operation_log' AND actual.column_name=expected.field_name
    WHERE actual.column_name IS NULL OR LOWER(actual.column_type)<>expected.expected_type OR actual.is_nullable<>expected.expected_null) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='工序工费迁移失败：project_operation_log前置字段不兼容';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='project_dispatch_history' AND table_type='BASE TABLE' AND engine='InnoDB') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='工序工费迁移失败：前置表project_dispatch_history缺失或引擎不兼容';
  END IF;
  IF EXISTS(SELECT 1 FROM (SELECT 'id' AS field_name, 'bigint' AS expected_type, 'NO' AS expected_null UNION ALL SELECT 'project_id' AS field_name, 'bigint' AS expected_type, 'NO' AS expected_null UNION ALL SELECT 'process_task_id' AS field_name, 'bigint' AS expected_type, 'NO' AS expected_null UNION ALL SELECT 'to_owner_user_id' AS field_name, 'bigint' AS expected_type, 'YES' AS expected_null UNION ALL SELECT 'to_owner_dept_id' AS field_name, 'bigint' AS expected_type, 'YES' AS expected_null UNION ALL SELECT 'before_snapshot' AS field_name, 'json' AS expected_type, 'YES' AS expected_null UNION ALL SELECT 'after_snapshot' AS field_name, 'json' AS expected_type, 'YES' AS expected_null UNION ALL SELECT 'tenant_id' AS field_name, 'bigint' AS expected_type, 'NO' AS expected_null) expected
    LEFT JOIN information_schema.columns actual ON actual.table_schema=DATABASE() AND actual.table_name='project_dispatch_history' AND actual.column_name=expected.field_name
    WHERE actual.column_name IS NULL OR LOWER(actual.column_type)<>expected.expected_type OR actual.is_nullable<>expected.expected_null) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='工序工费迁移失败：project_dispatch_history前置字段不兼容';
  END IF;
  IF NOT EXISTS(SELECT 1 FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='project_cost_ledger'
    GROUP BY index_name HAVING COUNT(*)=2 AND MIN(non_unique)=0 AND MAX(non_unique)=0 AND SUM(sub_part IS NOT NULL)=0
    AND GROUP_CONCAT(column_name ORDER BY seq_in_index)='tenant_id,idempotency_key') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='工序工费迁移失败：成本流水租户幂等唯一键缺失';
  END IF;
  CREATE TABLE IF NOT EXISTS project_process_labor (
   id bigint NOT NULL AUTO_INCREMENT,
   project_id bigint NOT NULL,
   process_task_id bigint NOT NULL,
   kind varchar(16) NOT NULL,
   action_type varchar(32) NOT NULL,
   amount decimal(18,2) NOT NULL,
   owner_dept_id bigint DEFAULT NULL,
   owner_user_id bigint DEFAULT NULL,
   operator_user_id bigint NOT NULL,
   reason varchar(500) DEFAULT NULL,
   request_id varchar(64) COLLATE utf8mb4_bin NOT NULL,
   fee_date date DEFAULT NULL,
   occur_date date DEFAULT NULL,
   ledger_id bigint DEFAULT NULL,
   dispatch_history_id bigint DEFAULT NULL,
   total_labor_amount decimal(20,2) DEFAULT NULL,
   creator varchar(64) DEFAULT '', create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
   updater varchar(64) DEFAULT '', update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
   deleted bit(1) NOT NULL DEFAULT b'0', tenant_id bigint NOT NULL DEFAULT 0,
   PRIMARY KEY (id),
   UNIQUE KEY uk_process_labor_request (tenant_id,process_task_id,kind,operator_user_id,request_id),
   KEY idx_process_labor_history (tenant_id,dispatch_history_id),
   KEY idx_process_labor_month (tenant_id,occur_date)
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

  IF EXISTS(SELECT 1 FROM (SELECT 'id' AS field_name, 'bigint' AS expected_type, 'NO' AS expected_null UNION ALL SELECT 'project_id' AS field_name, 'bigint' AS expected_type, 'NO' AS expected_null UNION ALL SELECT 'process_task_id' AS field_name, 'bigint' AS expected_type, 'NO' AS expected_null UNION ALL SELECT 'kind' AS field_name, 'varchar(16)' AS expected_type, 'NO' AS expected_null UNION ALL SELECT 'action_type' AS field_name, 'varchar(32)' AS expected_type, 'NO' AS expected_null UNION ALL SELECT 'amount' AS field_name, 'decimal(18,2)' AS expected_type, 'NO' AS expected_null UNION ALL SELECT 'owner_dept_id' AS field_name, 'bigint' AS expected_type, 'YES' AS expected_null UNION ALL SELECT 'owner_user_id' AS field_name, 'bigint' AS expected_type, 'YES' AS expected_null UNION ALL SELECT 'operator_user_id' AS field_name, 'bigint' AS expected_type, 'NO' AS expected_null UNION ALL SELECT 'reason' AS field_name, 'varchar(500)' AS expected_type, 'YES' AS expected_null UNION ALL SELECT 'request_id' AS field_name, 'varchar(64)' AS expected_type, 'NO' AS expected_null UNION ALL SELECT 'fee_date' AS field_name, 'date' AS expected_type, 'YES' AS expected_null UNION ALL SELECT 'occur_date' AS field_name, 'date' AS expected_type, 'YES' AS expected_null UNION ALL SELECT 'ledger_id' AS field_name, 'bigint' AS expected_type, 'YES' AS expected_null UNION ALL SELECT 'dispatch_history_id' AS field_name, 'bigint' AS expected_type, 'YES' AS expected_null UNION ALL SELECT 'total_labor_amount' AS field_name, 'decimal(20,2)' AS expected_type, 'YES' AS expected_null UNION ALL SELECT 'creator' AS field_name, 'varchar(64)' AS expected_type, 'YES' AS expected_null UNION ALL SELECT 'create_time' AS field_name, 'datetime' AS expected_type, 'NO' AS expected_null UNION ALL SELECT 'updater' AS field_name, 'varchar(64)' AS expected_type, 'YES' AS expected_null UNION ALL SELECT 'update_time' AS field_name, 'datetime' AS expected_type, 'NO' AS expected_null UNION ALL SELECT 'deleted' AS field_name, 'bit(1)' AS expected_type, 'NO' AS expected_null UNION ALL SELECT 'tenant_id' AS field_name, 'bigint' AS expected_type, 'NO' AS expected_null) expected
    LEFT JOIN information_schema.columns actual ON actual.table_schema=DATABASE() AND actual.table_name='project_process_labor' AND actual.column_name=expected.field_name
    WHERE actual.column_name IS NULL OR LOWER(actual.column_type)<>expected.expected_type OR actual.is_nullable<>expected.expected_null) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='工序工费迁移失败：费用事实字段类型或可空定义不兼容';
  END IF;
  IF NOT EXISTS(SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='project_process_labor' AND engine='InnoDB' AND table_collation='utf8mb4_unicode_ci') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='工序工费迁移失败：费用事实引擎或字符集不兼容';
  END IF;
  IF NOT EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_process_labor' AND column_name='request_id' AND character_set_name='utf8mb4' AND collation_name='utf8mb4_bin') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='工序工费迁移失败：提交标识必须使用utf8mb4_bin';
  END IF;
  IF NOT EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_process_labor' AND column_name='id' AND extra='auto_increment') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='工序工费迁移失败：事实主键必须自增';
  END IF;
  IF NOT EXISTS(SELECT 1 FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='project_process_labor' AND index_name='PRIMARY' GROUP BY index_name HAVING COUNT(*)=1 AND GROUP_CONCAT(column_name ORDER BY seq_in_index)='id' AND SUM(sub_part IS NOT NULL)=0) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='工序工费迁移失败：事实主键结构不兼容';
  END IF;
  IF NOT EXISTS(SELECT 1 FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='project_process_labor' AND index_name='uk_process_labor_request'
    GROUP BY index_name HAVING COUNT(*)=5 AND MIN(non_unique)=0 AND MAX(non_unique)=0 AND SUM(sub_part IS NOT NULL)=0
    AND GROUP_CONCAT(column_name ORDER BY seq_in_index)='tenant_id,process_task_id,kind,operator_user_id,request_id') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='工序工费迁移失败：租户请求唯一键结构不兼容';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='project_process_labor' AND non_unique=0 AND index_name NOT IN ('PRIMARY','uk_process_labor_request')) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='工序工费迁移失败：存在额外唯一键限制正常追加';
  END IF;
  DO RELEASE_LOCK('zxjx_ph2_018_process_labor');
END$$
CALL ph2_018_process_labor()$$
DROP PROCEDURE ph2_018_process_labor$$
DELIMITER ;
SELECT 'PH2-018 工序工费事实迁移完成' AS result;

-- ===== 17 / 36 project_monthly_expense_migration_20261021.sql =====
-- PH2-041 A：月费单笔、月度聚合、完整载荷命令和月份互斥，不创建分摊表。
-- 先核对已有定义；缺前置或定义冲突时中文拒绝，不自动修表，不使用 --force。
-- DDL 隐式提交，执行失败保留现场；不改写历史业务、菜单、角色或套餐。
SET NAMES utf8mb4;
DELIMITER $$
DROP PROCEDURE IF EXISTS ph2_041_monthly_expense$$
CREATE PROCEDURE ph2_041_monthly_expense()
BEGIN
  DECLARE lock_ok INT DEFAULT 0;
  DECLARE invalid_field VARCHAR(255);
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    DROP TEMPORARY TABLE IF EXISTS ph2_041_expected_columns;
    DROP TEMPORARY TABLE IF EXISTS ph2_041_expected_indexes;
    IF lock_ok = 1 THEN DO RELEASE_LOCK('zxjx_ph2_041_monthly_expense'); END IF;
    RESIGNAL;
  END;
  IF DATABASE() IS NULL THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='月度费用迁移失败：未选择数据库';
  END IF;
  SELECT GET_LOCK('zxjx_ph2_041_monthly_expense',0) INTO lock_ok;
  IF lock_ok IS NULL OR lock_ok <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='月度费用迁移失败：未取得迁移锁';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE()
      AND table_name='project_operation_log' AND table_type='BASE TABLE' AND engine='InnoDB') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='月度费用迁移失败：操作记录前置表缺失或引擎不兼容';
  END IF;
  IF EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE()
      AND table_name IN ('project_monthly_expense_month_guard','project_monthly_expense_group',
        'project_monthly_expense','project_monthly_expense_command')
      AND (table_type<>'BASE TABLE' OR engine<>'InnoDB' OR table_collation<>'utf8mb4_unicode_ci')) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='月度费用迁移失败：已有业务表引擎或字符集不兼容';
  END IF;

  DROP TEMPORARY TABLE IF EXISTS ph2_041_expected_columns;
  CREATE TEMPORARY TABLE ph2_041_expected_columns (
    table_name VARCHAR(64) NOT NULL,
    column_name VARCHAR(64) NOT NULL,
    column_type VARCHAR(32) NOT NULL,
    nullable VARCHAR(3) NOT NULL,
    default_value VARCHAR(64) NULL,
    extra_value VARCHAR(64) NOT NULL,
    collation_value VARCHAR(64) NULL
  );
  INSERT INTO ph2_041_expected_columns VALUES
    ('project_operation_log','id','bigint','NO',NULL,'auto_increment',NULL),
    ('project_operation_log','object_code','varchar(64)','NO',NULL,'','utf8mb4_unicode_ci'),
    ('project_operation_log','biz_id','bigint','NO',NULL,'',NULL),
    ('project_operation_log','project_id','bigint','YES',NULL,'',NULL),
    ('project_operation_log','action_type','varchar(64)','NO',NULL,'','utf8mb4_unicode_ci'),
    ('project_operation_log','action_name','varchar(100)','NO',NULL,'','utf8mb4_unicode_ci'),
    ('project_operation_log','reason','varchar(500)','YES',NULL,'','utf8mb4_unicode_ci'),
    ('project_operation_log','operator_user_id','bigint','YES',NULL,'',NULL),
    ('project_operation_log','operator_dept_id','bigint','YES',NULL,'',NULL),
    ('project_operation_log','operate_time','datetime','NO','current_timestamp','',NULL),
    ('project_operation_log','before_snapshot','json','YES',NULL,'',NULL),
    ('project_operation_log','after_snapshot','json','YES',NULL,'',NULL),
    ('project_operation_log','remark','varchar(500)','YES',NULL,'','utf8mb4_unicode_ci'),
    ('project_operation_log','creator','varchar(64)','YES',NULL,'','utf8mb4_unicode_ci'),
    ('project_operation_log','create_time','datetime','NO','current_timestamp','',NULL),
    ('project_operation_log','updater','varchar(64)','YES',NULL,'','utf8mb4_unicode_ci'),
    ('project_operation_log','update_time','datetime','NO','current_timestamp','on update current_timestamp',NULL),
    ('project_operation_log','deleted','bit(1)','NO','b''0''','',NULL),
    ('project_operation_log','tenant_id','bigint','NO','0','',NULL),
    ('project_monthly_expense_month_guard','tenant_id','bigint','NO',NULL,'',NULL),
    ('project_monthly_expense_month_guard','expense_month','char(7)','NO',NULL,'','utf8mb4_unicode_ci'),
    ('project_monthly_expense_group','id','bigint','NO',NULL,'auto_increment',NULL),
    ('project_monthly_expense_group','expense_month','char(7)','NO',NULL,'','utf8mb4_unicode_ci'),
    ('project_monthly_expense_group','expense_type','varchar(32)','NO',NULL,'','utf8mb4_unicode_ci'),
    ('project_monthly_expense_group','confirmed_total_amount','decimal(38,2)','NO','0.00','',NULL),
    ('project_monthly_expense_group','version','bigint','NO','0','',NULL),
    ('project_monthly_expense_group','total_basis','decimal(38,2)','NO','0.00','',NULL),
    ('project_monthly_expense_group','project_amount','decimal(38,2)','NO','0.00','',NULL),
    ('project_monthly_expense_group','company_amount','decimal(38,2)','NO','0.00','',NULL),
    ('project_monthly_expense_group','tail_project_id','bigint','YES',NULL,'',NULL),
    ('project_monthly_expense_group','creator','varchar(64)','YES','','','utf8mb4_unicode_ci'),
    ('project_monthly_expense_group','create_time','datetime','NO','current_timestamp','',NULL),
    ('project_monthly_expense_group','updater','varchar(64)','YES','','','utf8mb4_unicode_ci'),
    ('project_monthly_expense_group','update_time','datetime','NO','current_timestamp','on update current_timestamp',NULL),
    ('project_monthly_expense_group','deleted','bit(1)','NO','b''0''','',NULL),
    ('project_monthly_expense_group','tenant_id','bigint','NO','0','',NULL),
    ('project_monthly_expense','id','bigint','NO',NULL,'auto_increment',NULL),
    ('project_monthly_expense','group_id','bigint','NO',NULL,'',NULL),
    ('project_monthly_expense','expense_month','char(7)','NO',NULL,'','utf8mb4_unicode_ci'),
    ('project_monthly_expense','expense_type','varchar(32)','NO',NULL,'','utf8mb4_unicode_ci'),
    ('project_monthly_expense','total_amount','decimal(18,2)','NO',NULL,'',NULL),
    ('project_monthly_expense','status','varchar(16)','NO','pending','','utf8mb4_unicode_ci'),
    ('project_monthly_expense','operator_user_id','bigint','NO',NULL,'',NULL),
    ('project_monthly_expense','confirm_user_id','bigint','YES',NULL,'',NULL),
    ('project_monthly_expense','confirm_time','datetime','YES',NULL,'',NULL),
    ('project_monthly_expense','creator','varchar(64)','YES','','','utf8mb4_unicode_ci'),
    ('project_monthly_expense','create_time','datetime','NO','current_timestamp','',NULL),
    ('project_monthly_expense','updater','varchar(64)','YES','','','utf8mb4_unicode_ci'),
    ('project_monthly_expense','update_time','datetime','NO','current_timestamp','on update current_timestamp',NULL),
    ('project_monthly_expense','deleted','bit(1)','NO','b''0''','',NULL),
    ('project_monthly_expense','tenant_id','bigint','NO','0','',NULL),
    ('project_monthly_expense_command','id','bigint','NO',NULL,'auto_increment',NULL),
    ('project_monthly_expense_command','group_id','bigint','NO',NULL,'',NULL),
    ('project_monthly_expense_command','record_id','bigint','NO',NULL,'',NULL),
    ('project_monthly_expense_command','action_type','varchar(40)','NO',NULL,'','utf8mb4_unicode_ci'),
    ('project_monthly_expense_command','request_id','varchar(64)','NO',NULL,'','utf8mb4_bin'),
    ('project_monthly_expense_command','operator_user_id','bigint','NO',NULL,'',NULL),
    ('project_monthly_expense_command','request_payload','longtext','NO',NULL,'','utf8mb4_unicode_ci'),
    ('project_monthly_expense_command','result_id','bigint','NO',NULL,'',NULL),
    ('project_monthly_expense_command','audit_id','bigint','NO',NULL,'',NULL),
    ('project_monthly_expense_command','creator','varchar(64)','YES','','','utf8mb4_unicode_ci'),
    ('project_monthly_expense_command','create_time','datetime','NO','current_timestamp','',NULL),
    ('project_monthly_expense_command','updater','varchar(64)','YES','','','utf8mb4_unicode_ci'),
    ('project_monthly_expense_command','update_time','datetime','NO','current_timestamp','on update current_timestamp',NULL),
    ('project_monthly_expense_command','deleted','bit(1)','NO','b''0''','',NULL),
    ('project_monthly_expense_command','tenant_id','bigint','NO','0','',NULL);
  SELECT MIN(CONCAT(expected.table_name,'.',expected.column_name)) INTO invalid_field
    FROM ph2_041_expected_columns expected
    JOIN information_schema.tables existing ON existing.table_schema=DATABASE() AND existing.table_name=expected.table_name
    LEFT JOIN information_schema.columns actual ON actual.table_schema=DATABASE()
      AND actual.table_name=expected.table_name AND actual.column_name=expected.column_name
    WHERE actual.column_name IS NULL OR LOWER(actual.column_type)<>expected.column_type
      OR actual.is_nullable<>expected.nullable
      OR (expected.column_type='datetime'
        AND NOT(LOWER(REPLACE(actual.column_default,'()','')) <=> expected.default_value))
      OR (expected.column_type<>'datetime'
        AND NOT(BINARY actual.column_default <=> BINARY expected.default_value))
      OR TRIM(LOWER(REPLACE(REPLACE(actual.extra,'DEFAULT_GENERATED',''),'()','')))<>expected.extra_value
      OR NOT(actual.collation_name <=> expected.collation_value)
      OR actual.generation_expression<>'';
  IF invalid_field IS NOT NULL THEN
    SET invalid_field=CONCAT('月度费用迁移失败：已有字段定义不兼容 ',invalid_field);
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT=invalid_field;
  END IF;
  IF EXISTS (SELECT 1 FROM information_schema.columns actual
      LEFT JOIN ph2_041_expected_columns expected ON expected.table_name=actual.table_name AND expected.column_name=actual.column_name
      WHERE actual.table_schema=DATABASE() AND expected.column_name IS NULL
        AND actual.table_name IN ('project_monthly_expense_month_guard','project_monthly_expense_group',
          'project_monthly_expense','project_monthly_expense_command')) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='月度费用迁移失败：已有业务表含非约定字段';
  END IF;

  DROP TEMPORARY TABLE IF EXISTS ph2_041_expected_indexes;
  CREATE TEMPORARY TABLE ph2_041_expected_indexes (
    table_name VARCHAR(64) NOT NULL, index_name VARCHAR(64) NOT NULL,
    columns_list VARCHAR(255) NOT NULL, non_unique INT NOT NULL
  );
  INSERT INTO ph2_041_expected_indexes VALUES
    ('project_operation_log','PRIMARY','id',0),
    ('project_monthly_expense_month_guard','PRIMARY','tenant_id,expense_month',0),
    ('project_monthly_expense_group','PRIMARY','id',0),
    ('project_monthly_expense_group','uk_monthly_expense_group','tenant_id,expense_month,expense_type',0),
    ('project_monthly_expense','PRIMARY','id',0),
    ('project_monthly_expense','idx_monthly_expense_month','tenant_id,expense_month,expense_type,status',1),
    ('project_monthly_expense_command','PRIMARY','id',0),
    ('project_monthly_expense_command','uk_monthly_expense_command','tenant_id,operator_user_id,action_type,request_id',0);
  IF EXISTS (SELECT 1 FROM ph2_041_expected_indexes expected
      JOIN information_schema.tables existing ON existing.table_schema=DATABASE() AND existing.table_name=expected.table_name
      LEFT JOIN (
        SELECT table_name,index_name,MIN(non_unique) AS non_unique,COUNT(*) AS column_count,
          GROUP_CONCAT(column_name ORDER BY seq_in_index) AS columns_list,
          SUM(sub_part IS NOT NULL) AS prefixes,MIN(index_type) AS index_type,MIN(is_visible) AS is_visible
        FROM information_schema.statistics WHERE table_schema=DATABASE() GROUP BY table_name,index_name
      ) actual ON actual.table_name=expected.table_name AND actual.index_name=expected.index_name
      WHERE actual.index_name IS NULL OR actual.non_unique<>expected.non_unique OR actual.columns_list<>expected.columns_list
        OR actual.column_count<>1+LENGTH(expected.columns_list)-LENGTH(REPLACE(expected.columns_list,',',''))
        OR actual.prefixes<>0 OR actual.index_type<>'BTREE' OR actual.is_visible<>'YES') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='月度费用迁移失败：主键、幂等唯一键或查询索引不兼容';
  END IF;
  IF EXISTS (SELECT 1 FROM information_schema.statistics actual
      LEFT JOIN ph2_041_expected_indexes expected ON expected.table_name=actual.table_name AND expected.index_name=actual.index_name
      WHERE actual.table_schema=DATABASE() AND actual.non_unique=0 AND expected.index_name IS NULL
        AND actual.table_name IN ('project_monthly_expense_month_guard','project_monthly_expense_group',
          'project_monthly_expense','project_monthly_expense_command')) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='月度费用迁移失败：额外唯一键限制正常多笔录入或请求身份';
  END IF;
  IF EXISTS (SELECT 1 FROM information_schema.table_constraints WHERE constraint_schema=DATABASE() AND constraint_type='FOREIGN KEY'
      AND table_name IN ('project_monthly_expense_month_guard','project_monthly_expense_group',
        'project_monthly_expense','project_monthly_expense_command')) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='月度费用迁移失败：已有业务表包含非约定外键';
  END IF;

  CREATE TABLE IF NOT EXISTS project_monthly_expense_month_guard (
    tenant_id BIGINT NOT NULL,
    expense_month CHAR(7) NOT NULL COMMENT '费用月份 yyyy-MM',
    PRIMARY KEY (tenant_id,expense_month)
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='月度费用月份互斥';
  CREATE TABLE IF NOT EXISTS project_monthly_expense_group (
    id BIGINT NOT NULL AUTO_INCREMENT,
    expense_month CHAR(7) NOT NULL COMMENT '费用月份 yyyy-MM',
    expense_type VARCHAR(32) NOT NULL COMMENT 'manufacturing/social_insurance',
    confirmed_total_amount DECIMAL(38,2) NOT NULL DEFAULT 0,
    version BIGINT NOT NULL DEFAULT 0,
    total_basis DECIMAL(38,2) NOT NULL DEFAULT 0,
    project_amount DECIMAL(38,2) NOT NULL DEFAULT 0,
    company_amount DECIMAL(38,2) NOT NULL DEFAULT 0,
    tail_project_id BIGINT NULL,
    creator VARCHAR(64) DEFAULT '',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater VARCHAR(64) DEFAULT '',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted BIT(1) NOT NULL DEFAULT b'0',
    tenant_id BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_monthly_expense_group (tenant_id,expense_month,expense_type)
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='月度费用当前合计与分摊结果';
  CREATE TABLE IF NOT EXISTS project_monthly_expense (
    id BIGINT NOT NULL AUTO_INCREMENT,
    group_id BIGINT NOT NULL,
    expense_month CHAR(7) NOT NULL COMMENT '费用月份 yyyy-MM',
    expense_type VARCHAR(32) NOT NULL COMMENT 'manufacturing/social_insurance',
    total_amount DECIMAL(18,2) NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'pending' COMMENT 'pending/confirmed',
    operator_user_id BIGINT NOT NULL,
    confirm_user_id BIGINT NULL,
    confirm_time DATETIME NULL,
    creator VARCHAR(64) DEFAULT '',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater VARCHAR(64) DEFAULT '',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted BIT(1) NOT NULL DEFAULT b'0',
    tenant_id BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_monthly_expense_month (tenant_id,expense_month,expense_type,status)
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='月度费用单笔录入';
  CREATE TABLE IF NOT EXISTS project_monthly_expense_command (
    id BIGINT NOT NULL AUTO_INCREMENT,
    group_id BIGINT NOT NULL,
    record_id BIGINT NOT NULL,
    action_type VARCHAR(40) NOT NULL,
    request_id VARCHAR(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
    operator_user_id BIGINT NOT NULL,
    request_payload LONGTEXT NOT NULL COMMENT '完整原始命令载荷，重试不得改写',
    result_id BIGINT NOT NULL,
    audit_id BIGINT NOT NULL,
    creator VARCHAR(64) DEFAULT '',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater VARCHAR(64) DEFAULT '',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted BIT(1) NOT NULL DEFAULT b'0',
    tenant_id BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_monthly_expense_command (tenant_id,operator_user_id,action_type,request_id)
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='月度费用完整载荷请求幂等';
  DROP TEMPORARY TABLE ph2_041_expected_columns;
  DROP TEMPORARY TABLE ph2_041_expected_indexes;
  DO RELEASE_LOCK('zxjx_ph2_041_monthly_expense');
END$$
CALL ph2_041_monthly_expense()$$
DROP PROCEDURE ph2_041_monthly_expense$$
DELIMITER ;
SELECT 'PH2-041 A 月度费用四表结构迁移完成；原业务及权限数据未修改' AS result;

-- ===== 18 / 36 project_monthly_expense_allocation_migration_20261021.sql =====
-- PH2-041/044 B：月份/类型分摊当前事实，旧版本由月费操作审计保存。
-- 仅新增分摊表；前置或已有定义冲突中文拒绝，不自动修改公共表，不使用 --force。
SET NAMES utf8mb4;
DELIMITER $$
DROP PROCEDURE IF EXISTS ph2_041_monthly_allocation$$
CREATE PROCEDURE ph2_041_monthly_allocation()
BEGIN
  DECLARE lock_ok INT DEFAULT 0;
  DECLARE invalid_field VARCHAR(255);
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    DROP TEMPORARY TABLE IF EXISTS ph2_041_allocation_columns;
    DROP TEMPORARY TABLE IF EXISTS ph2_041_allocation_indexes;
    IF lock_ok = 1 THEN DO RELEASE_LOCK('zxjx_ph2_041_monthly_allocation'); END IF;
    RESIGNAL;
  END;
  IF DATABASE() IS NULL THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='月费分摊迁移失败：未选择数据库';
  END IF;
  SELECT GET_LOCK('zxjx_ph2_041_monthly_allocation',0) INTO lock_ok;
  IF lock_ok IS NULL OR lock_ok <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='月费分摊迁移失败：未取得迁移锁';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE()
      AND table_name IN ('project_monthly_expense_group','project_cost_ledger','project_company_cost')
      AND table_type='BASE TABLE' AND engine='InnoDB') <> 3 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='月费分摊迁移失败：月费组、项目台账或公司成本前置缺失或引擎不兼容';
  END IF;
  IF EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE()
      AND table_name='project_monthly_expense_allocation'
      AND (table_type<>'BASE TABLE' OR engine<>'InnoDB' OR table_collation<>'utf8mb4_unicode_ci')) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='月费分摊迁移失败：已有分摊表引擎或字符集不兼容';
  END IF;

  DROP TEMPORARY TABLE IF EXISTS ph2_041_allocation_columns;
  CREATE TEMPORARY TABLE ph2_041_allocation_columns (
    table_name VARCHAR(64) NOT NULL,
    column_name VARCHAR(64) NOT NULL,
    column_type VARCHAR(32) NOT NULL,
    nullable VARCHAR(3) NOT NULL,
    default_value VARCHAR(64) NULL,
    extra_value VARCHAR(64) NOT NULL,
    collation_value VARCHAR(64) NULL
  );
  INSERT INTO ph2_041_allocation_columns VALUES
    ('project_monthly_expense_group','id','bigint','NO',NULL,'auto_increment',NULL),
    ('project_monthly_expense_group','expense_month','char(7)','NO',NULL,'','utf8mb4_unicode_ci'),
    ('project_monthly_expense_group','expense_type','varchar(32)','NO',NULL,'','utf8mb4_unicode_ci'),
    ('project_monthly_expense_group','confirmed_total_amount','decimal(38,2)','NO','0.00','',NULL),
    ('project_monthly_expense_group','version','bigint','NO','0','',NULL),
    ('project_monthly_expense_group','total_basis','decimal(38,2)','NO','0.00','',NULL),
    ('project_monthly_expense_group','project_amount','decimal(38,2)','NO','0.00','',NULL),
    ('project_monthly_expense_group','company_amount','decimal(38,2)','NO','0.00','',NULL),
    ('project_monthly_expense_group','tail_project_id','bigint','YES',NULL,'',NULL),
    ('project_monthly_expense_group','deleted','bit(1)','NO','b''0''','',NULL),
    ('project_monthly_expense_group','tenant_id','bigint','NO','0','',NULL),
    ('project_cost_ledger','id','bigint','NO',NULL,'auto_increment',NULL),
    ('project_cost_ledger','project_id','bigint','NO',NULL,'',NULL),
    ('project_cost_ledger','source_type','varchar(50)','NO',NULL,'','utf8mb4_unicode_ci'),
    ('project_cost_ledger','source_id','bigint','NO',NULL,'',NULL),
    ('project_cost_ledger','cost_type','varchar(64)','NO',NULL,'','utf8mb4_unicode_ci'),
    ('project_cost_ledger','amount','decimal(18,2)','NO',NULL,'',NULL),
    ('project_cost_ledger','occur_date','date','NO',NULL,'',NULL),
    ('project_cost_ledger','idempotency_key','varchar(100)','YES',NULL,'','utf8mb4_unicode_ci'),
    ('project_cost_ledger','deleted','bit(1)','NO','b''0''','',NULL),
    ('project_cost_ledger','tenant_id','bigint','NO','0','',NULL),
    ('project_company_cost','id','bigint','NO',NULL,'auto_increment',NULL),
    ('project_company_cost','occur_date','date','NO',NULL,'',NULL),
    ('project_company_cost','cost_type','text','NO',NULL,'','utf8mb4_unicode_ci'),
    ('project_company_cost','amount','decimal(18,2)','NO',NULL,'',NULL),
    ('project_company_cost','source_type','varchar(32)','NO',NULL,'','utf8mb4_unicode_ci'),
    ('project_company_cost','source_id','bigint','YES',NULL,'',NULL),
    ('project_company_cost','source_document_id','bigint','YES',NULL,'',NULL),
    ('project_company_cost','request_id','varchar(64)','YES',NULL,'','utf8mb4_bin'),
    ('project_company_cost','operator_user_id','bigint','NO',NULL,'',NULL),
    ('project_company_cost','deleted','bit(1)','NO','b''0''','',NULL),
    ('project_company_cost','tenant_id','bigint','NO','0','',NULL),
    ('project_monthly_expense_allocation','id','bigint','NO',NULL,'auto_increment',NULL),
    ('project_monthly_expense_allocation','group_id','bigint','NO',NULL,'',NULL),
    ('project_monthly_expense_allocation','project_id','bigint','NO',NULL,'',NULL),
    ('project_monthly_expense_allocation','ledger_id','bigint','YES',NULL,'',NULL),
    ('project_monthly_expense_allocation','project_code','varchar(64)','NO',NULL,'','utf8mb4_unicode_ci'),
    ('project_monthly_expense_allocation','project_name','varchar(200)','NO',NULL,'','utf8mb4_unicode_ci'),
    ('project_monthly_expense_allocation','basis','decimal(38,2)','NO',NULL,'',NULL),
    ('project_monthly_expense_allocation','ratio','varchar(128)','NO',NULL,'','utf8mb4_unicode_ci'),
    ('project_monthly_expense_allocation','unrounded_amount','varchar(128)','NO',NULL,'','utf8mb4_unicode_ci'),
    ('project_monthly_expense_allocation','rounded_amount','decimal(38,2)','NO',NULL,'',NULL),
    ('project_monthly_expense_allocation','tail_adjustment','decimal(38,2)','NO',NULL,'',NULL),
    ('project_monthly_expense_allocation','amount','decimal(18,2)','NO',NULL,'',NULL),
    ('project_monthly_expense_allocation','version','bigint','NO','0','',NULL),
    ('project_monthly_expense_allocation','creator','varchar(64)','YES','','','utf8mb4_unicode_ci'),
    ('project_monthly_expense_allocation','create_time','datetime','NO','current_timestamp','',NULL),
    ('project_monthly_expense_allocation','updater','varchar(64)','YES','','','utf8mb4_unicode_ci'),
    ('project_monthly_expense_allocation','update_time','datetime','NO','current_timestamp','on update current_timestamp',NULL),
    ('project_monthly_expense_allocation','deleted','bit(1)','NO','b''0''','',NULL),
    ('project_monthly_expense_allocation','tenant_id','bigint','NO','0','',NULL);
  SELECT MIN(CONCAT(expected.table_name,'.',expected.column_name)) INTO invalid_field
    FROM ph2_041_allocation_columns expected
    JOIN information_schema.tables existing ON existing.table_schema=DATABASE() AND existing.table_name=expected.table_name
    LEFT JOIN information_schema.columns actual ON actual.table_schema=DATABASE()
      AND actual.table_name=expected.table_name AND actual.column_name=expected.column_name
    WHERE actual.column_name IS NULL OR LOWER(actual.column_type)<>expected.column_type
      OR actual.is_nullable<>expected.nullable
      OR (expected.column_type='datetime'
        AND NOT(LOWER(REPLACE(actual.column_default,'()','')) <=> expected.default_value))
      OR (expected.column_type<>'datetime'
        AND NOT(BINARY actual.column_default <=> BINARY expected.default_value))
      OR TRIM(LOWER(REPLACE(REPLACE(actual.extra,'DEFAULT_GENERATED',''),'()','')))<>expected.extra_value
      OR NOT(actual.collation_name <=> expected.collation_value)
      OR actual.generation_expression<>'';
  IF invalid_field IS NOT NULL THEN
    SET invalid_field=CONCAT('月费分摊迁移失败：已有字段定义不兼容 ',invalid_field);
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT=invalid_field;
  END IF;
  IF EXISTS (SELECT 1 FROM information_schema.columns actual
      LEFT JOIN ph2_041_allocation_columns expected ON expected.table_name=actual.table_name AND expected.column_name=actual.column_name
      WHERE actual.table_schema=DATABASE() AND actual.table_name='project_monthly_expense_allocation'
        AND expected.column_name IS NULL) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='月费分摊迁移失败：已有分摊表含非约定字段';
  END IF;

  DROP TEMPORARY TABLE IF EXISTS ph2_041_allocation_indexes;
  CREATE TEMPORARY TABLE ph2_041_allocation_indexes (
    table_name VARCHAR(64) NOT NULL, index_name VARCHAR(64) NOT NULL,
    columns_list VARCHAR(255) NOT NULL, non_unique INT NOT NULL
  );
  INSERT INTO ph2_041_allocation_indexes VALUES
    ('project_monthly_expense_group','PRIMARY','id',0),
    ('project_monthly_expense_group','uk_monthly_expense_group','tenant_id,expense_month,expense_type',0),
    ('project_cost_ledger','PRIMARY','id',0),
    ('project_cost_ledger','uk_cost_ledger_source','source_type,source_id,cost_type,tenant_id',0),
    ('project_cost_ledger','uk_cost_ledger_idempotency','tenant_id,idempotency_key',0),
    ('project_company_cost','PRIMARY','id',0),
    ('project_company_cost','uk_company_cost_request','tenant_id,operator_user_id,request_id',0),
    ('project_company_cost','idx_company_cost_source','tenant_id,source_type,source_id',1),
    ('project_monthly_expense_allocation','PRIMARY','id',0),
    ('project_monthly_expense_allocation','uk_monthly_expense_allocation','tenant_id,group_id,project_id',0);
  IF EXISTS (SELECT 1 FROM ph2_041_allocation_indexes expected
      JOIN information_schema.tables existing ON existing.table_schema=DATABASE() AND existing.table_name=expected.table_name
      LEFT JOIN (
        SELECT table_name,index_name,MIN(non_unique) AS non_unique,COUNT(*) AS column_count,
          GROUP_CONCAT(column_name ORDER BY seq_in_index) AS columns_list,
          SUM(sub_part IS NOT NULL) AS prefixes,MIN(index_type) AS index_type,MIN(is_visible) AS is_visible
        FROM information_schema.statistics WHERE table_schema=DATABASE() GROUP BY table_name,index_name
      ) actual ON actual.table_name=expected.table_name AND actual.index_name=expected.index_name
      WHERE actual.index_name IS NULL OR actual.non_unique<>expected.non_unique OR NOT(actual.columns_list <=> expected.columns_list)
        OR actual.column_count<>1+LENGTH(expected.columns_list)-LENGTH(REPLACE(expected.columns_list,',',''))
        OR actual.prefixes<>0 OR actual.index_type<>'BTREE' OR actual.is_visible<>'YES') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='月费分摊迁移失败：前置索引或分摊来源唯一键不兼容';
  END IF;
  IF EXISTS (SELECT 1 FROM information_schema.statistics actual
      LEFT JOIN ph2_041_allocation_indexes expected ON expected.table_name=actual.table_name AND expected.index_name=actual.index_name
      WHERE actual.table_schema=DATABASE() AND actual.table_name='project_monthly_expense_allocation'
        AND actual.non_unique=0 AND expected.index_name IS NULL) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='月费分摊迁移失败：已有分摊表包含非约定唯一键';
  END IF;
  IF EXISTS (SELECT 1 FROM information_schema.table_constraints WHERE constraint_schema=DATABASE()
      AND table_name='project_monthly_expense_allocation' AND constraint_type IN ('FOREIGN KEY','CHECK')) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='月费分摊迁移失败：已有分摊表包含非约定外键或检查约束';
  END IF;

  CREATE TABLE IF NOT EXISTS project_monthly_expense_allocation (
    id BIGINT NOT NULL AUTO_INCREMENT,
    group_id BIGINT NOT NULL,
    project_id BIGINT NOT NULL,
    ledger_id BIGINT NULL COMMENT '同事务过账后回填，退出分摊仍保留',
    project_code VARCHAR(64) NOT NULL,
    project_name VARCHAR(200) NOT NULL,
    basis DECIMAL(38,2) NOT NULL,
    ratio VARCHAR(128) NOT NULL COMMENT 'DECIMAL128比例计算详情',
    unrounded_amount VARCHAR(128) NOT NULL COMMENT 'DECIMAL128未舍入金额详情',
    rounded_amount DECIMAL(38,2) NOT NULL,
    tail_adjustment DECIMAL(38,2) NOT NULL COMMENT '本项目实际尾差，可为负数',
    amount DECIMAL(18,2) NOT NULL COMMENT '当前有效目的地金额',
    version BIGINT NOT NULL DEFAULT 0,
    creator VARCHAR(64) DEFAULT '',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater VARCHAR(64) DEFAULT '',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted BIT(1) NOT NULL DEFAULT b'0',
    tenant_id BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_monthly_expense_allocation (tenant_id,group_id,project_id)
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='月度费用当前项目分摊事实';
  DROP TEMPORARY TABLE ph2_041_allocation_columns;
  DROP TEMPORARY TABLE ph2_041_allocation_indexes;
  DO RELEASE_LOCK('zxjx_ph2_041_monthly_allocation');
END$$
CALL ph2_041_monthly_allocation()$$
DROP PROCEDURE ph2_041_monthly_allocation$$
DELIMITER ;
SELECT 'PH2-041/044 B 月费分摊表迁移完成；原业务及权限数据未修改' AS result;

-- ===== 19 / 36 project_rework_labor_migration_20261021.sql =====
-- PH2-024：逐月实际返工工费的不可变上报事实，不回填、不改写旧业务数据。
-- 缺前置或已有定义不兼容时中文拒绝，不自动修复旧表；禁止--force。
-- MySQL DDL隐式提交，失败保留现场，核对已生效结构后重跑，不自动删表回退。
SET NAMES utf8mb4;
DELIMITER $$
DROP PROCEDURE IF EXISTS ph2_024_rework_labor$$
CREATE PROCEDURE ph2_024_rework_labor()
BEGIN
  DECLARE lock_ok INT DEFAULT 0;
  DECLARE invalid_field VARCHAR(128);
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    IF lock_ok = 1 THEN DO RELEASE_LOCK('zxjx_ph2_024_rework_labor'); END IF;
    RESIGNAL;
  END;
  IF DATABASE() IS NULL THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='返工逐月工费迁移失败：未选择数据库';
  END IF;
  SELECT GET_LOCK('zxjx_ph2_024_rework_labor', 10) INTO lock_ok;
  IF lock_ok <> 1 OR lock_ok IS NULL THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='返工逐月工费迁移失败：未取得迁移锁';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE()
      AND table_name IN ('project_base','project_rework_record','project_cost_ledger','project_cost_revision','project_operation_log')
      AND table_type='BASE TABLE' AND engine='InnoDB') <> 5 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='返工逐月工费迁移失败：项目、返工、成本或审计前置表缺失或引擎不兼容';
  END IF;

  DROP TEMPORARY TABLE IF EXISTS ph2_024_rework_expected;
  CREATE TEMPORARY TABLE ph2_024_rework_expected (
    table_name VARCHAR(64) NOT NULL,
    column_name VARCHAR(64) NOT NULL,
    column_type VARCHAR(32) NOT NULL,
    nullable VARCHAR(3) NOT NULL
  );
  INSERT INTO ph2_024_rework_expected VALUES
    ('project_base','id','bigint','NO'),
    ('project_base','tenant_id','bigint','NO'),
    ('project_rework_record','id','bigint','NO'),
    ('project_rework_record','project_id','bigint','NO'),
    ('project_rework_record','status','varchar(50)','NO'),
    ('project_rework_record','cost_amount','decimal(18,2)','NO'),
    ('project_rework_record','fee_date','date','YES'),
    ('project_rework_record','tenant_id','bigint','NO'),
    ('project_cost_ledger','id','bigint','NO'),
    ('project_cost_ledger','project_id','bigint','NO'),
    ('project_cost_ledger','source_type','varchar(50)','NO'),
    ('project_cost_ledger','source_id','bigint','NO'),
    ('project_cost_ledger','source_document_id','bigint','YES'),
    ('project_cost_ledger','cost_type','varchar(64)','NO'),
    ('project_cost_ledger','amount','decimal(18,2)','NO'),
    ('project_cost_ledger','occur_date','date','NO'),
    ('project_cost_ledger','idempotency_key','varchar(100)','YES'),
    ('project_cost_ledger','tenant_id','bigint','NO'),
    ('project_cost_revision','id','bigint','NO'),
    ('project_cost_revision','ledger_id','bigint','NO'),
    ('project_cost_revision','revision_key','varchar(100)','NO'),
    ('project_cost_revision','before_amount','decimal(18,2)','NO'),
    ('project_cost_revision','after_amount','decimal(18,2)','NO'),
    ('project_cost_revision','before_occur_date','date','YES'),
    ('project_cost_revision','after_occur_date','date','YES'),
    ('project_cost_revision','reason','varchar(500)','NO'),
    ('project_cost_revision','tenant_id','bigint','NO'),
    ('project_operation_log','id','bigint','NO'),
    ('project_operation_log','project_id','bigint','YES'),
    ('project_operation_log','object_code','varchar(64)','NO'),
    ('project_operation_log','biz_id','bigint','NO'),
    ('project_operation_log','action_type','varchar(64)','NO'),
    ('project_operation_log','action_name','varchar(100)','NO'),
    ('project_operation_log','before_snapshot','json','YES'),
    ('project_operation_log','after_snapshot','json','YES'),
    ('project_operation_log','tenant_id','bigint','NO');
  SELECT MIN(CONCAT(expected.table_name,'.',expected.column_name)) INTO invalid_field
    FROM ph2_024_rework_expected expected
    LEFT JOIN information_schema.columns actual ON actual.table_schema=DATABASE()
      AND actual.table_name=expected.table_name AND actual.column_name=expected.column_name
    WHERE actual.column_name IS NULL OR LOWER(actual.column_type)<>expected.column_type
      OR actual.is_nullable<>expected.nullable OR actual.extra LIKE '%VIRTUAL%' OR actual.extra LIKE '%STORED%';
  IF invalid_field IS NOT NULL THEN
    SET invalid_field=CONCAT('返工逐月工费迁移失败：前置字段缺失或不兼容 ',invalid_field);
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT=invalid_field;
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE()
      AND ((table_name='project_rework_record' AND column_name='fee_date')
        OR (table_name='project_cost_revision' AND column_name IN ('before_occur_date','after_occur_date')))
      AND (column_default IS NOT NULL OR extra<>'')) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='返工逐月工费迁移失败：原工费日期或修订日期默认定义不兼容';
  END IF;
  IF NOT EXISTS(SELECT 1 FROM information_schema.statistics WHERE table_schema=DATABASE()
      AND table_name='project_cost_ledger' GROUP BY index_name
      HAVING COUNT(*)=2 AND MIN(non_unique)=0 AND MAX(non_unique)=0 AND SUM(sub_part IS NOT NULL)=0
        AND GROUP_CONCAT(column_name ORDER BY seq_in_index)='tenant_id,idempotency_key') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='返工逐月工费迁移失败：成本流水租户幂等唯一键缺失';
  END IF;
  IF NOT EXISTS(SELECT 1 FROM information_schema.statistics WHERE table_schema=DATABASE()
      AND table_name='project_cost_revision' GROUP BY index_name
      HAVING COUNT(*)=2 AND MIN(non_unique)=0 AND MAX(non_unique)=0 AND SUM(sub_part IS NOT NULL)=0
        AND GROUP_CONCAT(column_name ORDER BY seq_in_index)='tenant_id,revision_key') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='返工逐月工费迁移失败：成本修订租户请求唯一键缺失';
  END IF;

  CREATE TABLE IF NOT EXISTS project_rework_labor (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '实际上报事实ID',
    project_id BIGINT NOT NULL COMMENT '项目ID',
    rework_id BIGINT NOT NULL COMMENT '返工单ID',
    amount DECIMAL(18,2) NOT NULL COMMENT '原始上报工费，更正不得覆盖',
    fee_date DATE NOT NULL COMMENT '原始上报费用日期，更正不得覆盖',
    operator_user_id BIGINT NOT NULL COMMENT '上报操作人',
    request_id VARCHAR(64) COLLATE utf8mb4_bin NOT NULL COMMENT '原始上报请求标识',
    remark VARCHAR(500) DEFAULT NULL COMMENT '原始上报备注',
    creator VARCHAR(64) DEFAULT '',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater VARCHAR(64) DEFAULT '',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted BIT(1) NOT NULL DEFAULT b'0',
    tenant_id BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_rework_labor_request (tenant_id,rework_id,operator_user_id,request_id),
    KEY idx_rework_labor_month (tenant_id,fee_date),
    KEY idx_rework_labor_rework (tenant_id,rework_id)
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='逐月实际返工工费上报事实';

  DELETE FROM ph2_024_rework_expected;
  INSERT INTO ph2_024_rework_expected VALUES
    ('project_rework_labor','id','bigint','NO'),
    ('project_rework_labor','project_id','bigint','NO'),
    ('project_rework_labor','rework_id','bigint','NO'),
    ('project_rework_labor','amount','decimal(18,2)','NO'),
    ('project_rework_labor','fee_date','date','NO'),
    ('project_rework_labor','operator_user_id','bigint','NO'),
    ('project_rework_labor','request_id','varchar(64)','NO'),
    ('project_rework_labor','remark','varchar(500)','YES'),
    ('project_rework_labor','creator','varchar(64)','YES'),
    ('project_rework_labor','create_time','datetime','NO'),
    ('project_rework_labor','updater','varchar(64)','YES'),
    ('project_rework_labor','update_time','datetime','NO'),
    ('project_rework_labor','deleted','bit(1)','NO'),
    ('project_rework_labor','tenant_id','bigint','NO');
  SELECT MIN(expected.column_name) INTO invalid_field FROM ph2_024_rework_expected expected
    LEFT JOIN information_schema.columns actual ON actual.table_schema=DATABASE()
      AND actual.table_name=expected.table_name AND actual.column_name=expected.column_name
    WHERE actual.column_name IS NULL OR LOWER(actual.column_type)<>expected.column_type
      OR actual.is_nullable<>expected.nullable OR actual.extra LIKE '%VIRTUAL%' OR actual.extra LIKE '%STORED%';
  IF invalid_field IS NOT NULL THEN
    SET invalid_field=CONCAT('返工逐月工费迁移失败：上报事实字段类型或可空定义不兼容 ',invalid_field);
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT=invalid_field;
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_rework_labor')<>14 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='返工逐月工费迁移失败：上报事实字段数量不兼容，不允许混入有效费用字段';
  END IF;
  IF NOT EXISTS(SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE()
      AND table_name='project_rework_labor' AND table_type='BASE TABLE' AND engine='InnoDB' AND table_collation='utf8mb4_unicode_ci') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='返工逐月工费迁移失败：上报事实引擎或字符集不兼容';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_rework_labor'
      AND character_set_name IS NOT NULL
      AND (character_set_name<>'utf8mb4' OR collation_name<>IF(column_name='request_id','utf8mb4_bin','utf8mb4_unicode_ci'))) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='返工逐月工费迁移失败：请求标识或文本字符集不兼容';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_rework_labor'
      AND ((column_name='id' AND extra<>'auto_increment')
        OR (column_name NOT IN ('id','create_time','update_time') AND extra<>'')
        OR (column_name IN ('id','project_id','rework_id','amount','fee_date','operator_user_id','request_id','remark') AND column_default IS NOT NULL)
        OR (column_name IN ('creator','updater') AND NOT(column_default <=> ''))
        OR (column_name IN ('create_time','update_time') AND NOT(LOWER(REPLACE(column_default,'()','')) <=> 'current_timestamp'))
        OR (column_name='create_time' AND extra LIKE '%on update%')
        OR (column_name='update_time' AND extra NOT LIKE '%on update CURRENT_TIMESTAMP%')
        OR (column_name='deleted' AND NOT(column_default <=> 'b''0'''))
        OR (column_name='tenant_id' AND NOT(column_default <=> '0')))) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='返工逐月工费迁移失败：上报事实自增、默认值或审计定义不兼容';
  END IF;
  IF EXISTS(SELECT 1 FROM (
      SELECT 'PRIMARY' AS index_name,'id' AS columns_list,0 AS non_unique
      UNION ALL SELECT 'uk_rework_labor_request','tenant_id,rework_id,operator_user_id,request_id',0
      UNION ALL SELECT 'idx_rework_labor_month','tenant_id,fee_date',1
      UNION ALL SELECT 'idx_rework_labor_rework','tenant_id,rework_id',1
    ) expected LEFT JOIN (
      SELECT index_name,MIN(non_unique) AS non_unique,GROUP_CONCAT(column_name ORDER BY seq_in_index) AS columns_list,
        SUM(sub_part IS NOT NULL) AS prefixes,MIN(index_type) AS index_type
      FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='project_rework_labor' GROUP BY index_name
    ) actual ON actual.index_name=expected.index_name
    WHERE actual.index_name IS NULL OR actual.non_unique<>expected.non_unique OR actual.columns_list<>expected.columns_list
      OR actual.prefixes<>0 OR actual.index_type<>'BTREE') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='返工逐月工费迁移失败：上报事实主键、幂等唯一键或查询索引不兼容';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='project_rework_labor'
      AND non_unique=0 AND index_name NOT IN ('PRIMARY','uk_rework_labor_request')) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='返工逐月工费迁移失败：存在额外唯一键限制正常实际上报';
  END IF;
  DROP TEMPORARY TABLE ph2_024_rework_expected;
  DO RELEASE_LOCK('zxjx_ph2_024_rework_labor');
END$$
CALL ph2_024_rework_labor()$$
DROP PROCEDURE ph2_024_rework_labor$$
DELIMITER ;
SELECT 'PH2-024 返工逐月实际工费事实迁移完成，原业务数据未修改' AS result;

-- ===== 20 / 36 project_phase2_warehouse_migration_20261022.sql =====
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

-- ===== 21 / 36 production-warehouse-segment.sql =====
-- PH2-035：生产升级组装段（待隔离验证，禁止单独执行）。
-- 将精确的 default 物理仓引用迁至同租户 WH_MATERIAL，不合并余额、不重算数量或金额。
-- 不使用开发库租户、仓编码或指定归档行例外；虚拟代码和归档流水快照保留。
-- 先核对生产预检、备份、停写；顺序：外协 virtual_flow → 仓库档案 → 本段 → 逐行仓。
-- 使用 mysql 批处理；禁止 --force。业务 DML 事务与 DDL 分离，DDL 不会回滚。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS ph2_035_material_store_production;
DELIMITER $$
CREATE PROCEDURE ph2_035_material_store_production()
main: BEGIN
  DECLARE v_lock INT DEFAULT 0;
  DECLARE v_release INT;
  DECLARE v_ddl INT DEFAULT 0;
  DECLARE v_expected BIGINT DEFAULT 0;
  DECLARE v_done BIGINT DEFAULT 0;
  DECLARE v_created BIGINT DEFAULT 0;
  DECLARE v_error TEXT;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    GET DIAGNOSTICS CONDITION 1 v_error = MESSAGE_TEXT;
    ROLLBACK;
    SELECT '物料库迁移失败：业务事务已回滚；已完成DDL不回滚' AS result,
      v_ddl AS removed_default_columns, v_expected AS planned_references,
      0 AS successful_references, v_expected AS failed_references, v_error AS reason;
    IF v_lock = 1 THEN
      SELECT RELEASE_LOCK('ph2_035_material_store_20261022') INTO v_release;
    END IF;
    RESIGNAL;
  END;
  IF DATABASE() IS NULL THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '物料库迁移失败：未选择数据库';
  END IF;
  SELECT GET_LOCK('ph2_035_material_store_20261022', 0) INTO v_lock;
  IF v_lock IS NULL OR v_lock <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '物料库迁移失败：已有迁移正在执行';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME IN ('project_warehouse','project_material','project_stock_balance','project_stock_ledger',
        'project_product_inbound','project_product_outbound','project_outsourcing_order',
        'project_outsourcing_issue','project_outsourcing_issue_item','project_outsourcing_receipt',
        'project_outsourcing_receipt_item') AND TABLE_TYPE='BASE TABLE' AND ENGINE='InnoDB') <> 11 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '物料库迁移失败：缺少基础表或表不是InnoDB';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME IN ('project_warehouse','project_material','project_stock_balance','project_stock_ledger',
        'project_product_inbound','project_product_outbound','project_outsourcing_order',
        'project_outsourcing_issue','project_outsourcing_issue_item','project_outsourcing_receipt',
        'project_outsourcing_receipt_item') AND COLUMN_NAME IN ('id','tenant_id')
      AND DATA_TYPE='bigint' AND IS_NULLABLE='NO') <> 22
    OR (SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME IN ('project_warehouse','project_material','project_stock_balance','project_stock_ledger',
        'project_product_inbound','project_product_outbound','project_outsourcing_order',
        'project_outsourcing_issue','project_outsourcing_issue_item','project_outsourcing_receipt',
        'project_outsourcing_receipt_item') AND INDEX_NAME='PRIMARY' AND COLUMN_NAME='id'
      AND SEQ_IN_INDEX=1 AND SUB_PART IS NULL) <> 11 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '物料库迁移失败：业务主键或租户字段结构不符';
  END IF;
  -- PH2-030后成品主单只保留历史仓引用，可空；真实余额/流水的仓库仍必须非空。
  IF (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME IN ('project_stock_balance','project_stock_ledger','project_product_inbound','project_product_outbound')
      AND ((COLUMN_NAME='warehouse_code' AND COLUMN_TYPE='varchar(64)'
        AND (IS_NULLABLE='NO' OR (TABLE_NAME IN ('project_product_inbound','project_product_outbound') AND IS_NULLABLE='YES'))
        AND (COLUMN_DEFAULT IS NULL OR BINARY COLUMN_DEFAULT=BINARY 'default'))
        OR (COLUMN_NAME='warehouse_name' AND COLUMN_TYPE='varchar(200)' AND IS_NULLABLE='YES'))) <> 8
    OR (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
      AND ((TABLE_NAME='project_outsourcing_issue_item' AND COLUMN_NAME='source_warehouse_code' AND COLUMN_TYPE='varchar(64)')
        OR (TABLE_NAME='project_outsourcing_issue_item' AND COLUMN_NAME='source_warehouse_name' AND COLUMN_TYPE='varchar(200)')
        OR (TABLE_NAME='project_outsourcing_receipt_item' AND COLUMN_NAME='target_warehouse_code' AND COLUMN_TYPE='varchar(64)')
        OR (TABLE_NAME='project_outsourcing_receipt_item' AND COLUMN_NAME='target_warehouse_name' AND COLUMN_TYPE='varchar(200)'))) <> 4
    OR NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='project_stock_ledger' AND COLUMN_NAME='scope_changes' AND DATA_TYPE='longtext')
    OR NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='project_outsourcing_order' AND COLUMN_NAME='virtual_flow' AND COLUMN_TYPE='bit(1)' AND IS_NULLABLE='NO') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '物料库迁移失败：仓库引用、流水JSON或外协虚拟标记结构不符';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='project_warehouse'
      AND ((COLUMN_NAME='code' AND COLUMN_TYPE='varchar(64)' AND IS_NULLABLE='NO')
        OR (COLUMN_NAME='name' AND COLUMN_TYPE='varchar(200)' AND IS_NULLABLE='NO')
        OR (COLUMN_NAME='status' AND DATA_TYPE='tinyint' AND IS_NULLABLE='NO')
        OR (COLUMN_NAME='deleted' AND COLUMN_TYPE='bit(1)' AND IS_NULLABLE='NO'))) <> 4
    OR NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='project_warehouse' AND NON_UNIQUE=0 GROUP BY INDEX_NAME
      HAVING GROUP_CONCAT(COLUMN_NAME ORDER BY SEQ_IN_INDEX)='tenant_id,code' AND SUM(SUB_PART IS NOT NULL)=0) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '物料库迁移失败：仓库档案结构或租户标识唯一键不符';
  END IF;

  -- 非默认实体仓没有生产映射时必须中止，不按名称推断实际仓库。
  -- 已归档余额的原非默认编码保留；发生唯一键碰撞时仍须人工核对。
  IF EXISTS (SELECT 1 FROM project_stock_balance b WHERE b.deleted=b'0'
        AND CAST(b.warehouse_code AS BINARY) NOT IN (CAST('default' AS BINARY),CAST('WH_MATERIAL' AS BINARY)))
    OR EXISTS (SELECT 1 FROM project_stock_ledger l WHERE l.deleted=b'0'
        AND CAST(l.warehouse_code AS BINARY) NOT IN (CAST('default' AS BINARY),CAST('WH_MATERIAL' AS BINARY))
        AND CAST(LEFT(l.warehouse_code,12) AS BINARY) <> CAST('outsourcing:' AS BINARY))
    OR EXISTS (SELECT 1 FROM project_product_inbound p WHERE p.warehouse_code IS NOT NULL
        AND CAST(p.warehouse_code AS BINARY) NOT IN (CAST('default' AS BINARY),CAST('WH_MATERIAL' AS BINARY)))
    OR EXISTS (SELECT 1 FROM project_product_outbound p WHERE p.warehouse_code IS NOT NULL
        AND CAST(p.warehouse_code AS BINARY) NOT IN (CAST('default' AS BINARY),CAST('WH_MATERIAL' AS BINARY)))
    OR EXISTS (SELECT 1 FROM project_outsourcing_issue_item i
        JOIN project_outsourcing_issue h ON h.id=i.issue_id AND h.tenant_id=i.tenant_id
        JOIN project_outsourcing_order o ON o.id=h.order_id AND o.tenant_id=h.tenant_id
        WHERE o.virtual_flow=b'0' AND i.source_warehouse_code IS NOT NULL
          AND CAST(i.source_warehouse_code AS BINARY) NOT IN (CAST('default' AS BINARY),CAST('WH_MATERIAL' AS BINARY))
          AND CAST(LEFT(i.source_warehouse_code,12) AS BINARY) <> CAST('outsourcing:' AS BINARY))
    OR EXISTS (SELECT 1 FROM project_outsourcing_receipt_item i
        JOIN project_outsourcing_receipt h ON h.id=i.receipt_id AND h.tenant_id=i.tenant_id
        JOIN project_outsourcing_order o ON o.id=h.order_id AND o.tenant_id=h.tenant_id
        WHERE o.virtual_flow=b'0' AND NULLIF(TRIM(i.target_warehouse_code),'') IS NOT NULL
          AND CAST(i.target_warehouse_code AS BINARY) NOT IN (CAST('default' AS BINARY),CAST('WH_MATERIAL' AS BINARY))
          AND CAST(LEFT(i.target_warehouse_code,12) AS BINARY) <> CAST('outsourcing:' AS BINARY)) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '物料库迁移失败：存在未确认映射的生产实体仓编码';
  END IF;
  IF EXISTS (SELECT 1 FROM project_outsourcing_receipt_item i
      WHERE NULLIF(TRIM(i.target_warehouse_code),'') IS NULL AND i.target_stock_ledger_id IS NOT NULL) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '物料库迁移失败：外协收货未记录目标仓但存在目标入库流水';
  END IF;

  -- 前置阶段只建立会话临时计划，不修改业务表。
  DROP TEMPORARY TABLE IF EXISTS ph2035_material_refs;
  CREATE TEMPORARY TABLE ph2035_material_refs (
    source_table VARCHAR(64) NOT NULL, row_id BIGINT NOT NULL, tenant_id BIGINT NOT NULL,
    PRIMARY KEY(source_table,row_id)
  ) ENGINE=InnoDB;
  INSERT INTO ph2035_material_refs
    SELECT 'project_stock_balance',id,tenant_id FROM project_stock_balance
      WHERE (BINARY warehouse_code=BINARY 'default')
    UNION ALL SELECT 'project_stock_ledger',id,tenant_id FROM project_stock_ledger
      WHERE BINARY warehouse_code=BINARY 'default'
    UNION ALL SELECT 'project_product_inbound',id,tenant_id FROM project_product_inbound
      WHERE BINARY warehouse_code=BINARY 'default'
    UNION ALL SELECT 'project_product_outbound',id,tenant_id FROM project_product_outbound
      WHERE BINARY warehouse_code=BINARY 'default'
    UNION ALL SELECT 'project_outsourcing_issue_item',i.id,i.tenant_id
      FROM project_outsourcing_issue_item i JOIN project_outsourcing_issue h ON h.id=i.issue_id AND h.tenant_id=i.tenant_id
      JOIN project_outsourcing_order o ON o.id=h.order_id AND o.tenant_id=h.tenant_id
      WHERE o.virtual_flow=b'0' AND (BINARY i.source_warehouse_code=BINARY 'default')
    UNION ALL SELECT 'project_outsourcing_receipt_item',i.id,i.tenant_id
      FROM project_outsourcing_receipt_item i JOIN project_outsourcing_receipt h ON h.id=i.receipt_id AND h.tenant_id=i.tenant_id
      JOIN project_outsourcing_order o ON o.id=h.order_id AND o.tenant_id=h.tenant_id
      WHERE o.virtual_flow=b'0' AND (BINARY i.target_warehouse_code=BINARY 'default');
  IF EXISTS (SELECT 1 FROM project_outsourcing_issue_item i
      LEFT JOIN project_outsourcing_issue h ON h.id=i.issue_id AND h.tenant_id=i.tenant_id
      LEFT JOIN project_outsourcing_order o ON o.id=h.order_id AND o.tenant_id=h.tenant_id
      WHERE NULLIF(TRIM(i.source_warehouse_code),'') IS NOT NULL AND o.id IS NULL)
    OR EXISTS (SELECT 1 FROM project_outsourcing_receipt_item i
      LEFT JOIN project_outsourcing_receipt h ON h.id=i.receipt_id AND h.tenant_id=i.tenant_id
      LEFT JOIN project_outsourcing_order o ON o.id=h.order_id AND o.tenant_id=h.tenant_id
      WHERE NULLIF(TRIM(i.target_warehouse_code),'') IS NOT NULL AND o.id IS NULL) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '物料库迁移失败：外协物理引用缺少同租户原单或订单';
  END IF;
  IF EXISTS (SELECT 1 FROM project_purchase_inbound_item i
        LEFT JOIN project_purchase_inbound p ON p.id=i.inbound_id AND p.tenant_id=i.tenant_id WHERE p.id IS NULL)
    OR EXISTS (SELECT 1 FROM project_material_requisition_item i
        LEFT JOIN project_material_requisition p ON p.id=i.requisition_id AND p.tenant_id=i.tenant_id WHERE p.id IS NULL)
    OR EXISTS (SELECT 1 FROM project_product_inbound_item i
        LEFT JOIN project_product_inbound p ON p.id=i.inbound_id AND p.tenant_id=i.tenant_id WHERE p.id IS NULL)
    OR EXISTS (SELECT 1 FROM project_product_outbound_item i
        LEFT JOIN project_product_outbound p ON p.id=i.outbound_id AND p.tenant_id=i.tenant_id WHERE p.id IS NULL) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '物料库迁移失败：逐行仓来源缺少同租户父单';
  END IF;
  IF EXISTS (SELECT 1 FROM project_stock_ledger WHERE scope_changes IS NOT NULL AND JSON_VALID(scope_changes)=0) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '物料库迁移失败：库存流水仓库快照不是合法JSON';
  END IF;
  IF EXISTS (SELECT 1 FROM project_stock_ledger WHERE scope_changes IS NOT NULL AND JSON_TYPE(CAST(scope_changes AS JSON))<>'ARRAY') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '物料库迁移失败：库存流水仓库快照不是数组';
  END IF;
  DROP TEMPORARY TABLE IF EXISTS ph2035_material_scopes;
  CREATE TEMPORARY TABLE ph2035_material_scopes (id BIGINT PRIMARY KEY, tenant_id BIGINT NOT NULL, scope_changes LONGTEXT NOT NULL) ENGINE=InnoDB;
  BEGIN
    DECLARE v_end INT DEFAULT 0;
    DECLARE v_id BIGINT;
    DECLARE v_tenant BIGINT;
    DECLARE v_json JSON;
    DECLARE v_node JSON;
    DECLARE v_text LONGTEXT;
    DECLARE v_token LONGTEXT;
    DECLARE v_key LONGTEXT;
    DECLARE v_replacement TEXT;
    DECLARE v_pos INT;
    DECLARE v_changed INT;
    DECLARE v_scan INT;
    DECLARE v_end_token INT;
    DECLARE v_value_start INT;
    DECLARE v_value_end INT;
    DECLARE v_depth INT;
    DECLARE v_node_index INT;
    DECLARE v_rewrite INT;
    DECLARE v_code_count INT;
    DECLARE v_name_count INT;
    DECLARE v_char CHAR(1);
    DECLARE scopes CURSOR FOR SELECT id,tenant_id,scope_changes FROM project_stock_ledger WHERE scope_changes IS NOT NULL;
    DECLARE CONTINUE HANDLER FOR NOT FOUND SET v_end=1;
    OPEN scopes;
    scope_loop: LOOP
      FETCH scopes INTO v_id,v_tenant,v_text;
      IF v_end=1 THEN LEAVE scope_loop; END IF;
      -- JSON只用于结构/标记读取；禁止将解析后的数字重新序列化回LONGTEXT。
      SET v_json=CAST(v_text AS JSON);
      SET v_pos=0, v_changed=0;
      WHILE v_pos<JSON_LENGTH(v_json) DO
        SET v_node=JSON_EXTRACT(v_json,CONCAT('$[',v_pos,']'));
        IF JSON_TYPE(v_node)<>'OBJECT' OR JSON_TYPE(JSON_EXTRACT(v_node,'$.warehouseCode'))<>'STRING'
          OR JSON_EXTRACT(v_node,'$.warehouseCode') IS NULL THEN
          SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '物料库迁移失败：流水快照节点缺少明确仓库标识';
        END IF;
        IF COALESCE(JSON_UNQUOTE(JSON_EXTRACT(v_node,'$.archived')),'false') NOT IN ('true','1')
          AND COALESCE(JSON_UNQUOTE(JSON_EXTRACT(v_node,'$.excludedSupplierBalance')),'false') NOT IN ('true','1')
          AND CAST(JSON_UNQUOTE(JSON_EXTRACT(v_node,'$.warehouseCode')) AS BINARY)
                NOT IN (CAST('default' AS BINARY), CAST('WH_MATERIAL' AS BINARY))
          AND CAST(LEFT(JSON_UNQUOTE(JSON_EXTRACT(v_node,'$.warehouseCode')),12) AS BINARY) <> CAST('outsourcing:' AS BINARY) THEN
          SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '物料库迁移失败：有效流水快照包含未确认的仓编码';
        END IF;
        IF (BINARY JSON_UNQUOTE(JSON_EXTRACT(v_node,'$.warehouseCode'))=BINARY 'default')
          AND COALESCE(JSON_UNQUOTE(JSON_EXTRACT(v_node,'$.archived')),'false') NOT IN ('true','1')
          AND COALESCE(JSON_UNQUOTE(JSON_EXTRACT(v_node,'$.excludedSupplierBalance')),'false') NOT IN ('true','1') THEN
          IF JSON_CONTAINS_PATH(v_node,'one','$.warehouseName')
            AND JSON_TYPE(JSON_EXTRACT(v_node,'$.warehouseName')) NOT IN ('STRING','NULL') THEN
            SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '物料库迁移失败：流水快照仓库名称类型不符';
          END IF;
          SET v_changed=1;
        END IF;
        SET v_pos=v_pos+1;
      END WHILE;
      IF v_changed=1 THEN
        -- 仅定位数组直接子对象的两个仓库字符串值；跳过完整JSON字符串及嵌套字段，
        -- 保留原数字、空白、字段顺序及归档节点的每一个字符，不执行全局文本替换。
        SET v_scan=1,v_depth=0,v_node_index=-1,v_rewrite=0;
        WHILE v_scan<=CHAR_LENGTH(v_text) DO
          SET v_char=SUBSTRING(v_text,v_scan,1);
          IF v_char IN ('{','[') THEN
            IF v_char='{' AND v_depth=1 THEN
              SET v_node_index=v_node_index+1,v_code_count=0,v_name_count=0;
              SET v_node=JSON_EXTRACT(v_json,CONCAT('$[',v_node_index,']'));
              SET v_rewrite=((BINARY JSON_UNQUOTE(JSON_EXTRACT(v_node,'$.warehouseCode'))=BINARY 'default')
                AND COALESCE(JSON_UNQUOTE(JSON_EXTRACT(v_node,'$.archived')),'false') NOT IN ('true','1')
                AND COALESCE(JSON_UNQUOTE(JSON_EXTRACT(v_node,'$.excludedSupplierBalance')),'false') NOT IN ('true','1'));
            END IF;
            SET v_depth=v_depth+1;
          ELSEIF v_char IN ('}',']') THEN
            SET v_depth=v_depth-1;
          ELSEIF v_char='"' THEN
            SET v_end_token=v_scan+1;
            token_end: WHILE v_end_token<=CHAR_LENGTH(v_text) DO
              IF ASCII(SUBSTRING(v_text,v_end_token,1))=92 THEN
                SET v_end_token=v_end_token+2;
              ELSEIF SUBSTRING(v_text,v_end_token,1)='"' THEN
                LEAVE token_end;
              ELSE
                SET v_end_token=v_end_token+1;
              END IF;
            END WHILE;
            SET v_token=SUBSTRING(v_text,v_scan,v_end_token-v_scan+1),v_scan=v_end_token;
            IF v_depth=2 AND v_rewrite=1 THEN
              SET v_key=JSON_UNQUOTE(v_token),v_value_start=v_end_token+1;
              WHILE ASCII(SUBSTRING(v_text,v_value_start,1)) IN (9,10,13,32) DO SET v_value_start=v_value_start+1; END WHILE;
              IF BINARY v_key IN (BINARY 'warehouseCode',BINARY 'warehouseName') AND SUBSTRING(v_text,v_value_start,1)=':' THEN
                IF BINARY v_key=BINARY 'warehouseCode' THEN SET v_code_count=v_code_count+1;
                ELSE SET v_name_count=v_name_count+1; END IF;
                IF v_code_count>1 OR v_name_count>1 THEN
                  SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '物料库迁移失败：流水快照仓库字段重复，禁止推断';
                END IF;
                SET v_value_start=v_value_start+1;
                WHILE ASCII(SUBSTRING(v_text,v_value_start,1)) IN (9,10,13,32) DO SET v_value_start=v_value_start+1; END WHILE;
                IF SUBSTRING(v_text,v_value_start,1)='"' THEN
                  SET v_value_end=v_value_start+1;
                  value_end: WHILE v_value_end<=CHAR_LENGTH(v_text) DO
                    IF ASCII(SUBSTRING(v_text,v_value_end,1))=92 THEN SET v_value_end=v_value_end+2;
                    ELSEIF SUBSTRING(v_text,v_value_end,1)='"' THEN LEAVE value_end;
                    ELSE SET v_value_end=v_value_end+1; END IF;
                  END WHILE;
                ELSE
                  -- 前置已限定仓库名称只能是字符串或JSON null。
                  SET v_value_end=v_value_start+3;
                END IF;
                SET v_replacement=JSON_QUOTE(IF(BINARY v_key=BINARY 'warehouseCode','WH_MATERIAL','物料库'));
                SET v_text=INSERT(v_text,v_value_start,v_value_end-v_value_start+1,v_replacement);
                SET v_scan=v_value_start+CHAR_LENGTH(v_replacement)-1;
              END IF;
            END IF;
          END IF;
          SET v_scan=v_scan+1;
        END WHILE;
        IF JSON_VALID(v_text)=0 THEN
          SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '物料库迁移失败：仓库快照精确替换后JSON无效';
        END IF;
        INSERT INTO ph2035_material_scopes VALUES(v_id,v_tenant,v_text);
      END IF;
    END LOOP;
    CLOSE scopes;
  END;
  DROP TEMPORARY TABLE IF EXISTS ph2035_material_tenants;
  CREATE TEMPORARY TABLE ph2035_material_tenants (tenant_id BIGINT PRIMARY KEY) ENGINE=InnoDB;
  INSERT INTO ph2035_material_tenants
    SELECT tenant_id FROM ph2035_material_refs UNION SELECT tenant_id FROM ph2035_material_scopes
    -- 旧采购/领料明细即使尚无余额、流水，逐行仓仍需同租户物料库。
    UNION SELECT tenant_id FROM project_purchase_inbound_item
    UNION SELECT tenant_id FROM project_material_requisition_item
    UNION SELECT tenant_id FROM project_product_inbound WHERE CAST(warehouse_code AS BINARY)=CAST('WH_MATERIAL' AS BINARY)
    UNION SELECT tenant_id FROM project_product_outbound WHERE CAST(warehouse_code AS BINARY)=CAST('WH_MATERIAL' AS BINARY)
    UNION SELECT tenant_id FROM project_stock_balance WHERE CAST(warehouse_code AS BINARY)=CAST('WH_MATERIAL' AS BINARY)
    UNION SELECT tenant_id FROM project_stock_ledger WHERE CAST(warehouse_code AS BINARY)=CAST('WH_MATERIAL' AS BINARY)
    UNION SELECT tenant_id FROM project_warehouse WHERE code='WH_MATERIAL';
  IF EXISTS (SELECT 1 FROM project_warehouse w JOIN ph2035_material_tenants t ON t.tenant_id=w.tenant_id
      WHERE (w.name='物料库' AND BINARY w.code<>BINARY 'WH_MATERIAL')
        OR (w.code='WH_MATERIAL' AND (BINARY w.code<>BINARY 'WH_MATERIAL' OR BINARY w.name<>BINARY '物料库'
          OR w.status<>0 OR w.deleted<>b'0'))
        OR w.code='default' OR w.name='默认仓库') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '物料库迁移失败：物料库标识、名称或可用状态冲突，请人工核对';
  END IF;
  IF EXISTS (SELECT 1 FROM project_stock_balance b JOIN ph2035_material_refs r
      ON r.source_table='project_stock_balance' AND r.row_id=b.id AND r.tenant_id=b.tenant_id
      JOIN project_stock_balance target
      ON target.tenant_id=b.tenant_id AND target.material_id=b.material_id AND target.project_id=b.project_id
        AND target.warehouse_code='WH_MATERIAL') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '物料库迁移失败：目标仓已有同物料范围余额，禁止自动合并';
  END IF;
  -- MySQL同一语句不能重复打开同一临时表，待迁移双源冲突独立核验。
  IF EXISTS (SELECT 1 FROM project_stock_balance b JOIN ph2035_material_refs r
      ON r.source_table='project_stock_balance' AND r.row_id=b.id AND r.tenant_id=b.tenant_id
      GROUP BY b.tenant_id,b.material_id,b.project_id HAVING COUNT(*)>1) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '物料库迁移失败：待迁移余额存在同物料范围冲突，禁止自动合并';
  END IF;
  IF EXISTS (SELECT 1 FROM project_stock_balance b LEFT JOIN project_material m ON m.id=b.material_id AND m.tenant_id=b.tenant_id
      WHERE b.deleted=b'0' AND (m.id IS NULL OR m.deleted<>b'0' OR b.project_id<>0
        OR b.current_qty<0 OR b.available_qty<0 OR b.available_qty>b.current_qty
        OR b.locked_qty<>b.current_qty-b.available_qty))
    OR EXISTS (SELECT 1 FROM project_material m LEFT JOIN (
      SELECT material_id,tenant_id,SUM(current_qty) qty,SUM(available_qty) available
      FROM project_stock_balance WHERE deleted=b'0' GROUP BY material_id,tenant_id
    ) b ON b.material_id=m.id AND b.tenant_id=m.tenant_id WHERE m.deleted=b'0'
      AND (m.current_stock<>COALESCE(b.qty,0) OR m.available_stock<>COALESCE(b.available,0))) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '物料库迁移失败：有效余额、租户归属或物料总量不一致';
  END IF;
  SELECT (SELECT COUNT(*) FROM ph2035_material_refs)+(SELECT COUNT(*) FROM ph2035_material_scopes) INTO v_expected;

  -- 所有数据/映射前置核验已通过。DDL不属于后面的业务事务。
  ALTER TABLE project_stock_balance ALTER COLUMN warehouse_code DROP DEFAULT;
  SET v_ddl=v_ddl+1;
  ALTER TABLE project_stock_ledger ALTER COLUMN warehouse_code DROP DEFAULT;
  SET v_ddl=v_ddl+1;
  ALTER TABLE project_product_inbound ALTER COLUMN warehouse_code DROP DEFAULT;
  SET v_ddl=v_ddl+1;
  ALTER TABLE project_product_outbound ALTER COLUMN warehouse_code DROP DEFAULT;
  SET v_ddl=v_ddl+1;
  SELECT '物料库迁移DDL阶段完成：四列已无默认仓默认值；业务事务尚未提交' AS result;
  START TRANSACTION;
  INSERT INTO project_warehouse(code,name,status,creator,updater,tenant_id)
    SELECT 'WH_MATERIAL','物料库',0,'PH2-035','PH2-035',t.tenant_id FROM ph2035_material_tenants t
    LEFT JOIN project_warehouse w ON w.tenant_id=t.tenant_id AND BINARY w.code=BINARY 'WH_MATERIAL' WHERE w.id IS NULL;
  SET v_created=ROW_COUNT();
  UPDATE project_stock_balance b JOIN ph2035_material_refs r ON r.source_table='project_stock_balance' AND r.row_id=b.id AND r.tenant_id=b.tenant_id
    SET b.warehouse_code='WH_MATERIAL',b.warehouse_name='物料库',b.update_time=b.update_time;
  SET v_done=v_done+ROW_COUNT();
  UPDATE project_stock_ledger b JOIN ph2035_material_refs r ON r.source_table='project_stock_ledger' AND r.row_id=b.id AND r.tenant_id=b.tenant_id
    SET b.warehouse_code='WH_MATERIAL',b.warehouse_name='物料库';
  SET v_done=v_done+ROW_COUNT();
  UPDATE project_product_inbound b JOIN ph2035_material_refs r ON r.source_table='project_product_inbound' AND r.row_id=b.id AND r.tenant_id=b.tenant_id
    SET b.warehouse_code='WH_MATERIAL',b.warehouse_name='物料库',b.update_time=b.update_time;
  SET v_done=v_done+ROW_COUNT();
  UPDATE project_product_outbound b JOIN ph2035_material_refs r ON r.source_table='project_product_outbound' AND r.row_id=b.id AND r.tenant_id=b.tenant_id
    SET b.warehouse_code='WH_MATERIAL',b.warehouse_name='物料库',b.update_time=b.update_time;
  SET v_done=v_done+ROW_COUNT();
  UPDATE project_outsourcing_issue_item b JOIN ph2035_material_refs r ON r.source_table='project_outsourcing_issue_item' AND r.row_id=b.id AND r.tenant_id=b.tenant_id
    SET b.source_warehouse_code='WH_MATERIAL',b.source_warehouse_name='物料库',b.update_time=b.update_time;
  SET v_done=v_done+ROW_COUNT();
  UPDATE project_outsourcing_receipt_item b JOIN ph2035_material_refs r ON r.source_table='project_outsourcing_receipt_item' AND r.row_id=b.id AND r.tenant_id=b.tenant_id
    SET b.target_warehouse_code='WH_MATERIAL',b.target_warehouse_name='物料库',b.update_time=b.update_time;
  SET v_done=v_done+ROW_COUNT();
  UPDATE project_stock_ledger b JOIN ph2035_material_scopes s ON s.id=b.id AND s.tenant_id=b.tenant_id SET b.scope_changes=s.scope_changes;
  SET v_done=v_done+ROW_COUNT();
  IF v_done<>v_expected THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '物料库迁移失败：实际更新引用数与迁移计划不符';
  END IF;
  COMMIT;
  SELECT '物料库迁移完成：仓库引用已更新；数量、成本、业务关联及历史审计未重算' AS result,
    v_created AS created_warehouses, v_expected AS processed_references, v_done AS successful_references,
    0 AS failed_references, '原操作日志、BPM及归档/虚拟快照保留原文' AS audit_boundary;
  SELECT w.tenant_id,w.id AS warehouse_id,w.code,w.name FROM project_warehouse w
    JOIN ph2035_material_tenants t ON t.tenant_id=w.tenant_id WHERE BINARY w.code=BINARY 'WH_MATERIAL' ORDER BY w.tenant_id;
  SELECT RELEASE_LOCK('ph2_035_material_store_20261022') INTO v_release;
  SET v_lock=0;
END$$
DELIMITER ;
CALL ph2_035_material_store_production();
DROP PROCEDURE ph2_035_material_store_production;

-- ===== 22 / 36 project_phase2_warehouse_items_migration_20261022.sql =====
-- PH2-030：四类单据逐行真实仓库。执行前完整备份并停止出入库/领料写入。
-- 顺序：035仓库档案DDL -> 035物料库历史迁移 -> 本脚本 -> 030业务代码。
-- 采购/领料旧明细归本租户WH_MATERIAL；成品旧明细按迁后父单实际仓回填。
-- 不改数量、金额、价格、主单仓历史、删除标记和审计时间，不新增批次或库存流水。
-- DDL不能回滚；明细回填在单一事务内，失败显式退出，可修复原因后重跑。禁止mysql --force。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS project_phase2_warehouse_items_20261022;
DELIMITER $$
CREATE PROCEDURE project_phase2_warehouse_items_20261022()
BEGIN
  DECLARE v_lock INT DEFAULT 0;
  DECLARE v_release INT;
  DECLARE v_index INT DEFAULT 1;
  DECLARE v_count INT;
  DECLARE v_table VARCHAR(64);
  DECLARE v_parent VARCHAR(64);
  DECLARE v_fk VARCHAR(32);
  DECLARE v_source VARCHAR(100);
  DECLARE v_phase VARCHAR(40) DEFAULT '前置结构核对';
  DECLARE v_reason TEXT;
  DECLARE v_error VARCHAR(128);
  DECLARE v_total BIGINT DEFAULT 0;
  DECLARE v_planned BIGINT DEFAULT 0;
  DECLARE v_written BIGINT DEFAULT 0;
  DECLARE v_committed BOOLEAN DEFAULT FALSE;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    GET DIAGNOSTICS CONDITION 1 v_reason = MESSAGE_TEXT;
    ROLLBACK;
    IF DATABASE() IS NOT NULL THEN
      DROP TEMPORARY TABLE IF EXISTS ph2_030_item_warehouse_map;
    END IF;
    IF v_lock = 1 THEN
      SELECT RELEASE_LOCK('project_phase2_warehouse_items_20261022') INTO v_release;
    END IF;
    -- 失败数按整批事务计；收紧DDL失败时回填已提交，另由失败阶段明确结构未完成。
    SELECT v_phase AS failure_phase, v_total AS checked_items, v_planned AS planned_items,
      IF(v_committed, v_total, 0) AS successful_items,
      IF(v_committed, 0, v_total) AS failed_items, v_reason AS failure_reason,
      v_committed AS backfill_committed,
      '未提交的明细回填已回滚；DDL及已提交阶段不会回滚，请核验后重跑' AS recovery;
    SET v_error = LEFT(CONCAT('逐行仓库迁移失败：', v_phase, '；', v_reason), 128);
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = v_error;
  END;
  IF DATABASE() IS NULL THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '未选择数据库';
  END IF;
  SELECT GET_LOCK('project_phase2_warehouse_items_20261022', 0) INTO v_lock;
  IF v_lock IS NULL OR v_lock <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '已有逐行仓库迁移正在执行';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME IN ('project_warehouse','project_purchase_inbound','project_purchase_inbound_item',
        'project_product_inbound','project_product_inbound_item','project_product_outbound',
        'project_product_outbound_item','project_material_requisition','project_material_requisition_item')
      AND ENGINE = 'InnoDB' AND TABLE_TYPE = 'BASE TABLE') <> 9 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '仓库及四类单据基础表缺失或不是InnoDB';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME IN ('project_product_inbound','project_product_outbound')
      AND COLUMN_NAME = 'warehouse_code' AND COLUMN_TYPE = 'varchar(64)' AND COLUMN_DEFAULT IS NULL) <> 2 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '请先完成035物料库迁移，主单仓字段须为无默认值的varchar(64)';
  END IF;

  -- 先核对全部四表，再执行DDL；允许前次失败留下的完整三列，拒绝部分列或不兼容列。
  WHILE v_index <= 4 DO
    SET v_table = ELT(v_index, 'project_purchase_inbound_item','project_product_inbound_item',
      'project_product_outbound_item','project_material_requisition_item');
    SELECT COUNT(*) INTO v_count FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = v_table AND COLUMN_NAME IN ('warehouse_id','warehouse_code','warehouse_name');
    IF v_count NOT IN (0,3) OR (v_count = 3 AND
        (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
          AND TABLE_NAME = v_table AND COLUMN_DEFAULT IS NULL AND EXTRA = '' AND (
            (COLUMN_NAME = 'warehouse_id' AND COLUMN_TYPE = 'bigint') OR
            (COLUMN_NAME = 'warehouse_code' AND COLUMN_TYPE = 'varchar(64)') OR
            (COLUMN_NAME = 'warehouse_name' AND COLUMN_TYPE = 'varchar(200)'))) <> 3) THEN
      SET v_error = CONCAT(v_table, '仓字段不完整或类型/默认值不兼容');
      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = v_error;
    END IF;
    SET v_index = v_index + 1;
  END WHILE;
  SET v_phase = '新增可回填仓字段';
  SET v_index = 1;
  WHILE v_index <= 4 DO
    SET v_table = ELT(v_index, 'project_purchase_inbound_item','project_product_inbound_item',
      'project_product_outbound_item','project_material_requisition_item');
    IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
        AND TABLE_NAME = v_table AND COLUMN_NAME = 'warehouse_id') THEN
      SET @ph2_030_sql = CONCAT('ALTER TABLE ', v_table,
        ' ADD warehouse_id BIGINT NULL COMMENT ''仓库ID'' AFTER material_id,',
        ' ADD warehouse_code VARCHAR(64) NULL COMMENT ''仓库编码快照'' AFTER warehouse_id,',
        ' ADD warehouse_name VARCHAR(200) NULL COMMENT ''仓库名称快照'' AFTER warehouse_code');
      PREPARE ph2_030_stmt FROM @ph2_030_sql;
      EXECUTE ph2_030_stmt;
      DEALLOCATE PREPARE ph2_030_stmt;
    END IF;
    SET v_index = v_index + 1;
  END WHILE;
  ALTER TABLE project_product_inbound MODIFY warehouse_code VARCHAR(64) NULL COMMENT '历史主单仓库编码，新单按明细选仓';
  ALTER TABLE project_product_outbound MODIFY warehouse_code VARCHAR(64) NULL COMMENT '历史主单仓库编码，新单按明细选仓';

  CREATE TEMPORARY TABLE ph2_030_item_warehouse_map (
    kind INT NOT NULL, item_id BIGINT NOT NULL, tenant_id BIGINT NOT NULL,
    parent_id BIGINT NULL, warehouse_id BIGINT NULL, warehouse_code VARCHAR(64) NULL,
    warehouse_name VARCHAR(200) NULL, source_code VARCHAR(64) NULL,
    target_id BIGINT NULL, target_code VARCHAR(64) NULL, target_name VARCHAR(200) NULL,
    PRIMARY KEY(kind,item_id)
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
  SET v_phase = '核对全部历史明细来源';
  START TRANSACTION;
  SET v_index = 1;
  WHILE v_index <= 4 DO
    SET v_parent = ELT(v_index, 'project_purchase_inbound','project_product_inbound',
      'project_product_outbound','project_material_requisition');
    SET v_fk = ELT(v_index, 'inbound_id','inbound_id','outbound_id','requisition_id');
    SET v_source = IF(v_index IN (1,4), '''WH_MATERIAL''', 'p.warehouse_code');
    SET @ph2_030_sql = CONCAT('INSERT INTO ph2_030_item_warehouse_map',
      ' (kind,item_id,tenant_id,parent_id,warehouse_id,warehouse_code,warehouse_name,source_code)',
      ' SELECT ', v_index, ',i.id,i.tenant_id,p.id,i.warehouse_id,i.warehouse_code,i.warehouse_name,',
      v_source, ' FROM ', v_parent, '_item i LEFT JOIN ', v_parent,
      ' p ON p.id=i.', v_fk, ' AND p.tenant_id=i.tenant_id');
    PREPARE ph2_030_stmt FROM @ph2_030_sql;
    EXECUTE ph2_030_stmt;
    DEALLOCATE PREPARE ph2_030_stmt;
    SET v_index = v_index + 1;
  END WHILE;
  SELECT COUNT(*) INTO v_total FROM ph2_030_item_warehouse_map;
  IF EXISTS (SELECT 1 FROM ph2_030_item_warehouse_map WHERE parent_id IS NULL) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '明细缺少同租户父单，禁止跳过孤儿或跨租户回填';
  END IF;
  IF EXISTS (SELECT 1 FROM ph2_030_item_warehouse_map WHERE
      ((warehouse_id IS NULL) + (warehouse_code IS NULL) + (warehouse_name IS NULL)) IN (1,2)
      OR (warehouse_id IS NOT NULL AND (warehouse_id <= 0 OR TRIM(warehouse_code) = '' OR TRIM(warehouse_name) = ''))) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '明细仓字段部分缺失、编号非法或快照为空，禁止猜测覆盖';
  END IF;
  -- 已有完整逐行仓按其自身ID/编码验证，不能用主单仓覆盖新多仓单；名称保留历史快照。
  UPDATE ph2_030_item_warehouse_map m JOIN project_warehouse w ON w.tenant_id = m.tenant_id
      AND w.deleted = b'0' AND w.id > 0 AND (
        (m.warehouse_id IS NULL AND BINARY w.code = BINARY m.source_code) OR
        (w.id = m.warehouse_id AND BINARY w.code = BINARY m.warehouse_code))
    SET m.target_id = w.id, m.target_code = w.code,
      m.target_name = IF(m.warehouse_id IS NULL, w.name, m.warehouse_name);
  IF EXISTS (SELECT 1 FROM ph2_030_item_warehouse_map WHERE target_id IS NULL
      OR TRIM(target_name) = '' OR target_code = 'default' OR target_code LIKE 'outsourcing%') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '真实仓来源缺失或矛盾，请核对035物料库迁移及本租户父单实际仓';
  END IF;
  SELECT COUNT(*) INTO v_planned FROM ph2_030_item_warehouse_map WHERE warehouse_id IS NULL;
  SET v_phase = '事务回填四类明细仓库';
  SET v_index = 1;
  WHILE v_index <= 4 DO
    SET v_table = ELT(v_index, 'project_purchase_inbound_item','project_product_inbound_item',
      'project_product_outbound_item','project_material_requisition_item');
    SET @ph2_030_sql = CONCAT('UPDATE ', v_table, ' i JOIN ph2_030_item_warehouse_map m',
      ' ON m.kind=', v_index, ' AND m.item_id=i.id AND m.tenant_id=i.tenant_id',
      ' SET i.warehouse_id=m.target_id,i.warehouse_code=m.target_code,i.warehouse_name=m.target_name',
      IF(v_index = 1, ',i.update_time=i.update_time', ''),
      ' WHERE m.warehouse_id IS NULL AND i.warehouse_id IS NULL AND i.warehouse_code IS NULL AND i.warehouse_name IS NULL');
    PREPARE ph2_030_stmt FROM @ph2_030_sql;
    EXECUTE ph2_030_stmt;
    SET v_written = v_written + ROW_COUNT();
    DEALLOCATE PREPARE ph2_030_stmt;
    SET @ph2_030_sql = CONCAT('SELECT COUNT(*) INTO @ph2_030_mismatch FROM ', v_table,
      ' i JOIN ph2_030_item_warehouse_map m ON m.kind=', v_index,
      ' AND m.item_id=i.id AND m.tenant_id=i.tenant_id WHERE',
      ' NOT(i.warehouse_id <=> m.target_id) OR NOT(BINARY i.warehouse_code <=> BINARY m.target_code)',
      ' OR NOT(BINARY i.warehouse_name <=> BINARY m.target_name)');
    PREPARE ph2_030_stmt FROM @ph2_030_sql;
    EXECUTE ph2_030_stmt;
    DEALLOCATE PREPARE ph2_030_stmt;
    IF @ph2_030_mismatch <> 0 THEN
      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '回填结果与核验来源不一致，整批回滚';
    END IF;
    SET v_index = v_index + 1;
  END WHILE;
  IF v_written <> v_planned THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '明细实际回填数量与计划数量不一致';
  END IF;
  COMMIT;
  SET v_committed = TRUE;
  -- DDL隐式提交，因此必填约束位于回填提交之后；若此阶段失败，已回填数据保留并支持重跑。
  SET v_phase = '回填已提交，收紧必填约束';
  SET v_index = 1;
  WHILE v_index <= 4 DO
    SET v_table = ELT(v_index, 'project_purchase_inbound_item','project_product_inbound_item',
      'project_product_outbound_item','project_material_requisition_item');
    SET @ph2_030_sql = CONCAT('ALTER TABLE ', v_table,
      ' MODIFY warehouse_id BIGINT NOT NULL COMMENT ''仓库ID'',',
      ' MODIFY warehouse_code VARCHAR(64) NOT NULL COMMENT ''仓库编码快照'',',
      ' MODIFY warehouse_name VARCHAR(200) NOT NULL COMMENT ''仓库名称快照''');
    PREPARE ph2_030_stmt FROM @ph2_030_sql;
    EXECUTE ph2_030_stmt;
    DEALLOCATE PREPARE ph2_030_stmt;
    SET v_index = v_index + 1;
  END WHILE;
  DROP TEMPORARY TABLE ph2_030_item_warehouse_map;
  SELECT RELEASE_LOCK('project_phase2_warehouse_items_20261022') INTO v_release;
  SET v_lock = 0;
  SELECT '逐行仓库迁移成功' AS result, v_total AS checked_items, v_written AS filled_items,
    v_total - v_written AS preserved_items, 0 AS failed_items;
END$$
DELIMITER ;
CALL project_phase2_warehouse_items_20261022();
DROP PROCEDURE project_phase2_warehouse_items_20261022;

-- ===== 23 / 36 project_phase2_stock_initialization_precision_20261026.sql =====
-- PH2-035：仅扩库存流水精度；旧数据不改写，MySQL 8，备份并单独授权后执行。
-- DDL隐式提交；禁止mysql --force。失败先核对，不自动回退或降精度。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS ph2_035_stock_initialization_precision_20261026;
DELIMITER $$
CREATE PROCEDURE ph2_035_stock_initialization_precision_20261026()
BEGIN
    DECLARE v_lock INT DEFAULT 0;
    DECLARE v_changed INT DEFAULT 0;
    DECLARE v_prepared BOOLEAN DEFAULT FALSE;
    DECLARE v_price_comment TEXT;
    DECLARE v_amount_comment TEXT;
    DECLARE v_message TEXT;
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        GET DIAGNOSTICS CONDITION 1 v_message = MESSAGE_TEXT;
        IF v_prepared THEN DEALLOCATE PREPARE ph2_init_precision; END IF;
        IF v_lock = 1 THEN DO RELEASE_LOCK('ph2_035_stock_initialization_precision_20261026'); END IF;
        IF v_message LIKE '库存初始化精度迁移失败：%' THEN RESIGNAL;
        ELSE
            SET v_message = LEFT(CONCAT('库存初始化精度迁移失败：数据库执行异常：',v_message),128);
            RESIGNAL SET MESSAGE_TEXT = v_message;
        END IF;
    END;
    IF DATABASE() IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存初始化精度迁移失败：未选择数据库';
    END IF;
    SELECT GET_LOCK('ph2_035_stock_initialization_precision_20261026',0) INTO v_lock;
    IF v_lock IS NULL OR v_lock<>1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存初始化精度迁移失败：已有迁移正在执行';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE()
        AND TABLE_NAME='project_stock_ledger' AND TABLE_TYPE='BASE TABLE' AND ENGINE='InnoDB') THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存初始化精度迁移失败：库存流水基础表不存在或引擎不符';
    END IF;
    -- 两列全部通过后再一次ALTER；不接受中间任意精度、可空、非零默认或生成列。
    IF (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
        AND TABLE_NAME='project_stock_ledger' AND IS_NULLABLE='NO' AND EXTRA=''
        AND COLUMN_DEFAULT IS NOT NULL AND CAST(COLUMN_DEFAULT AS DECIMAL(42,12))=0
        AND ((COLUMN_NAME='unit_price' AND COLUMN_TYPE IN('decimal(18,2)','decimal(24,8)'))
          OR (COLUMN_NAME='amount' AND COLUMN_TYPE IN('decimal(18,2)','decimal(42,12)'))))<>2 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存初始化精度迁移失败：字段精度或属性不兼容';
    END IF;
    SELECT COLUMN_COMMENT INTO v_price_comment FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='project_stock_ledger' AND COLUMN_NAME='unit_price';
    SELECT COLUMN_COMMENT INTO v_amount_comment FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='project_stock_ledger' AND COLUMN_NAME='amount';
    IF EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
        AND TABLE_NAME='project_stock_ledger' AND COLUMN_NAME IN('unit_price','amount') AND COLUMN_TYPE='decimal(18,2)') THEN
        SET @ph2_init_precision_sql=CONCAT('ALTER TABLE project_stock_ledger ',
            'MODIFY unit_price DECIMAL(24,8) NOT NULL DEFAULT 0 COMMENT ',QUOTE(v_price_comment),
            ', MODIFY amount DECIMAL(42,12) NOT NULL DEFAULT 0 COMMENT ',QUOTE(v_amount_comment));
        PREPARE ph2_init_precision FROM @ph2_init_precision_sql;
        SET v_prepared=TRUE;
        EXECUTE ph2_init_precision;
        DEALLOCATE PREPARE ph2_init_precision;
        SET v_prepared=FALSE;
        SET @ph2_init_precision_sql=NULL;
        SET v_changed=1;
    END IF;
    IF (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
        AND TABLE_NAME='project_stock_ledger'
        AND ((COLUMN_NAME='unit_price' AND COLUMN_TYPE='decimal(24,8)')
          OR (COLUMN_NAME='amount' AND COLUMN_TYPE='decimal(42,12)')))<>2 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存初始化精度迁移失败：目标精度核验不通过';
    END IF;
    DO RELEASE_LOCK('ph2_035_stock_initialization_precision_20261026');
    SELECT v_changed AS altered_tables, 0 AS rewritten_business_rows;
END$$
DELIMITER ;
CALL ph2_035_stock_initialization_precision_20261026();
DROP PROCEDURE ph2_035_stock_initialization_precision_20261026;
SELECT '库存初始化精度迁移完成：流水单价8位、计算金额12位，未改写旧业务数据' AS result;

-- ===== 24 / 36 project_phase2_stock_batch_migration_20261026.sql =====
-- PH2-031：只新增批次、耗用及价版本结构，不回填历史，不改变余额/成本/原单。
-- MySQL 8；必须指定数据库，使用 mysql 批处理，禁止 --force。DDL 隐式提交，见同名说明。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS project_phase2_stock_batch_20261026;
DELIMITER $$
CREATE PROCEDURE project_phase2_stock_batch_20261026()
BEGIN
  DECLARE v_lock INT DEFAULT 0;
  DECLARE v_release INT;
  DECLARE v_existing INT DEFAULT 0;
  DECLARE v_invalid VARCHAR(128);
  DECLARE v_phase VARCHAR(24) DEFAULT '前置检查';
  DECLARE v_error VARCHAR(128);
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    GET DIAGNOSTICS CONDITION 1 v_error = MESSAGE_TEXT;
    DROP TEMPORARY TABLE IF EXISTS ph2_batch_expected_column;
    DROP TEMPORARY TABLE IF EXISTS ph2_batch_expected_index;
    IF v_lock = 1 THEN
      SELECT RELEASE_LOCK('project_phase2_stock_batch_20261026') INTO v_release;
    END IF;
    SELECT CONCAT('批次追溯迁移失败：',v_phase) AS result, 3 AS planned_tables,
      v_existing AS existing_tables, v_error AS reason;
    RESIGNAL;
  END;
  IF DATABASE() IS NULL THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '批次追溯迁移失败：未选择数据库';
  END IF;
  SELECT GET_LOCK('project_phase2_stock_batch_20261026', 0) INTO v_lock;
  IF v_lock IS NULL OR v_lock <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '批次追溯迁移失败：已有迁移正在执行';
  END IF;

  -- 只核对结构前置，不读取或推断任何历史业务归属。
  SELECT MIN(e.table_name) INTO v_invalid FROM (
    SELECT 'project_warehouse' table_name
    UNION ALL SELECT 'project_stock_ledger'
    UNION ALL SELECT 'project_purchase_inbound_item'
    UNION ALL SELECT 'project_product_inbound_item'
    UNION ALL SELECT 'project_product_outbound_item'
    UNION ALL SELECT 'project_material_requisition_item'
  ) e LEFT JOIN information_schema.TABLES t ON t.TABLE_SCHEMA=DATABASE() AND t.TABLE_NAME=e.table_name
  WHERE t.TABLE_NAME IS NULL OR t.TABLE_TYPE<>'BASE TABLE' OR t.ENGINE<>'InnoDB';
  IF v_invalid IS NOT NULL THEN
    SET v_error=CONCAT('批次追溯迁移失败：缺少前置表 ',v_invalid);
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT=v_error;
  END IF;
  SELECT MIN(CONCAT(t.TABLE_NAME,'.',e.column_name)) INTO v_invalid
  FROM information_schema.TABLES t CROSS JOIN (
    SELECT 'id' column_name, 'bigint' column_type
    UNION ALL SELECT 'tenant_id','bigint'
    UNION ALL SELECT 'deleted','bit(1)'
    UNION ALL SELECT 'warehouse_id','bigint'
  ) e LEFT JOIN information_schema.COLUMNS c ON c.TABLE_SCHEMA=t.TABLE_SCHEMA
    AND c.TABLE_NAME=t.TABLE_NAME AND c.COLUMN_NAME=e.column_name
  WHERE t.TABLE_SCHEMA=DATABASE()
    AND t.TABLE_NAME IN ('project_warehouse','project_stock_ledger','project_purchase_inbound_item',
      'project_product_inbound_item','project_product_outbound_item','project_material_requisition_item')
    AND (e.column_name<>'warehouse_id' OR t.TABLE_NAME IN ('project_purchase_inbound_item',
      'project_product_inbound_item','project_product_outbound_item','project_material_requisition_item'))
    AND (c.COLUMN_NAME IS NULL OR REPLACE(c.COLUMN_TYPE,'bigint(20)','bigint')<>e.column_type
      OR c.IS_NULLABLE<>'NO' OR c.EXTRA LIKE '%GENERATED%' AND c.EXTRA NOT LIKE '%DEFAULT_GENERATED%');
  IF v_invalid IS NOT NULL THEN
    SET v_error=CONCAT('批次追溯迁移失败：前置字段不兼容 ',v_invalid);
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT=v_error;
  END IF;

  SET v_phase='已有三表契约核对';
  SELECT COUNT(*) INTO v_existing FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE()
    AND TABLE_NAME IN ('project_stock_batch','project_stock_batch_consumption','project_stock_batch_price_revision');
  IF EXISTS (SELECT 1 FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE()
    AND TABLE_NAME IN ('project_stock_batch','project_stock_batch_consumption','project_stock_batch_price_revision')
    AND (TABLE_TYPE<>'BASE TABLE' OR ENGINE<>'InnoDB' OR TABLE_COLLATION<>'utf8mb4_unicode_ci')) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='批次追溯迁移失败：已有表类型、引擎或排序规则不兼容';
  END IF;
  CREATE TEMPORARY TABLE ph2_batch_expected_column (
    table_name VARCHAR(64), column_name VARCHAR(64), column_type VARCHAR(64),
    nullable VARCHAR(3), default_value VARCHAR(64) NULL, extra VARCHAR(64),
    PRIMARY KEY(table_name,column_name)
  );
  INSERT INTO ph2_batch_expected_column VALUES
    ('project_stock_batch', 'id', 'bigint', 'NO', NULL, 'auto_increment'),
    ('project_stock_batch', 'source_type', 'varchar(50)', 'NO', NULL, ''),
    ('project_stock_batch', 'source_id', 'bigint', 'NO', NULL, ''),
    ('project_stock_batch', 'source_document_id', 'bigint', 'YES', NULL, ''),
    ('project_stock_batch', 'purchase_plan_item_id', 'bigint', 'YES', NULL, ''),
    ('project_stock_batch', 'stock_ledger_id', 'bigint', 'NO', NULL, ''),
    ('project_stock_batch', 'warehouse_id', 'bigint', 'NO', NULL, ''),
    ('project_stock_batch', 'warehouse_code', 'varchar(64)', 'NO', NULL, ''),
    ('project_stock_batch', 'warehouse_name', 'varchar(200)', 'NO', NULL, ''),
    ('project_stock_batch', 'material_id', 'bigint', 'NO', NULL, ''),
    ('project_stock_batch', 'material_code', 'varchar(64)', 'YES', NULL, ''),
    ('project_stock_batch', 'material_name', 'varchar(255)', 'NO', NULL, ''),
    ('project_stock_batch', 'spec_model', 'varchar(200)', 'YES', NULL, ''),
    ('project_stock_batch', 'unit', 'varchar(64)', 'YES', NULL, ''),
    ('project_stock_batch', 'inbound_time', 'datetime', 'NO', NULL, ''),
    ('project_stock_batch', 'inbound_qty', 'decimal(18,4)', 'NO', NULL, ''),
    ('project_stock_batch', 'remaining_qty', 'decimal(18,4)', 'NO', NULL, ''),
    ('project_stock_batch', 'original_unit_price', 'decimal(24,8)', 'NO', NULL, ''),
    ('project_stock_batch', 'effective_unit_price', 'decimal(24,8)', 'NO', NULL, ''),
    ('project_stock_batch', 'price_version', 'int', 'NO', '0', ''),
    ('project_stock_batch', 'creator', 'varchar(64)', 'YES', '', ''),
    ('project_stock_batch', 'create_time', 'datetime', 'NO', 'current_timestamp', ''),
    ('project_stock_batch', 'updater', 'varchar(64)', 'YES', '', ''),
    ('project_stock_batch', 'update_time', 'datetime', 'NO', 'current_timestamp', 'on update current_timestamp'),
    ('project_stock_batch', 'deleted', 'bit(1)', 'NO', 'b''0''', ''),
    ('project_stock_batch', 'tenant_id', 'bigint', 'NO', '0', ''),
    ('project_stock_batch_consumption', 'id', 'bigint', 'NO', NULL, 'auto_increment'),
    ('project_stock_batch_consumption', 'batch_id', 'bigint', 'NO', NULL, ''),
    ('project_stock_batch_consumption', 'stock_ledger_id', 'bigint', 'NO', NULL, ''),
    ('project_stock_batch_consumption', 'biz_type', 'varchar(50)', 'NO', NULL, ''),
    ('project_stock_batch_consumption', 'biz_id', 'bigint', 'NO', NULL, ''),
    ('project_stock_batch_consumption', 'biz_item_id', 'bigint', 'NO', NULL, ''),
    ('project_stock_batch_consumption', 'qty', 'decimal(18,4)', 'NO', NULL, ''),
    ('project_stock_batch_consumption', 'unit_price', 'decimal(24,8)', 'NO', NULL, ''),
    ('project_stock_batch_consumption', 'amount', 'decimal(42,12)', 'NO', NULL, ''),
    ('project_stock_batch_consumption', 'price_version', 'int', 'NO', NULL, ''),
    ('project_stock_batch_consumption', 'creator', 'varchar(64)', 'YES', '', ''),
    ('project_stock_batch_consumption', 'create_time', 'datetime', 'NO', 'current_timestamp', ''),
    ('project_stock_batch_consumption', 'deleted', 'bit(1)', 'NO', 'b''0''', ''),
    ('project_stock_batch_consumption', 'tenant_id', 'bigint', 'NO', '0', ''),
    ('project_stock_batch_price_revision', 'id', 'bigint', 'NO', NULL, 'auto_increment'),
    ('project_stock_batch_price_revision', 'batch_id', 'bigint', 'NO', NULL, ''),
    ('project_stock_batch_price_revision', 'version', 'int', 'NO', NULL, ''),
    ('project_stock_batch_price_revision', 'cost_adjustment_id', 'bigint', 'NO', NULL, ''),
    ('project_stock_batch_price_revision', 'before_unit_price', 'decimal(24,8)', 'NO', NULL, ''),
    ('project_stock_batch_price_revision', 'after_unit_price', 'decimal(24,8)', 'NO', NULL, ''),
    ('project_stock_batch_price_revision', 'reason', 'varchar(500)', 'NO', NULL, ''),
    ('project_stock_batch_price_revision', 'creator', 'varchar(64)', 'YES', '', ''),
    ('project_stock_batch_price_revision', 'create_time', 'datetime', 'NO', 'current_timestamp', ''),
    ('project_stock_batch_price_revision', 'deleted', 'bit(1)', 'NO', 'b''0''', ''),
    ('project_stock_batch_price_revision', 'tenant_id', 'bigint', 'NO', '0', '');
  -- 全部已有新表都先核对；不先建其他缺失表后才发现不兼容。
  SELECT MIN(CONCAT(e.table_name,'.',e.column_name)) INTO v_invalid
  FROM ph2_batch_expected_column e
  JOIN information_schema.TABLES t ON t.TABLE_SCHEMA=DATABASE() AND t.TABLE_NAME=e.table_name
  LEFT JOIN information_schema.COLUMNS c ON c.TABLE_SCHEMA=DATABASE()
    AND c.TABLE_NAME=e.table_name AND c.COLUMN_NAME=e.column_name
  WHERE c.COLUMN_NAME IS NULL
    OR REPLACE(REPLACE(c.COLUMN_TYPE,'bigint(20)','bigint'),'int(11)','int')<>e.column_type
    OR c.IS_NULLABLE<>e.nullable
    OR NOT (LOWER(REPLACE(c.COLUMN_DEFAULT,'()','')) <=> e.default_value)
    OR TRIM(REPLACE(LOWER(c.EXTRA),'default_generated',''))<>e.extra
    OR (c.CHARACTER_SET_NAME IS NOT NULL AND c.COLLATION_NAME<>'utf8mb4_unicode_ci');
  IF v_invalid IS NOT NULL THEN
    SET v_error=CONCAT('批次追溯迁移失败：字段不兼容 ',v_invalid);
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT=v_error;
  END IF;
  IF EXISTS (SELECT 1 FROM information_schema.COLUMNS c
    LEFT JOIN ph2_batch_expected_column e ON e.table_name=c.TABLE_NAME AND e.column_name=c.COLUMN_NAME
    WHERE c.TABLE_SCHEMA=DATABASE()
      AND c.TABLE_NAME IN ('project_stock_batch','project_stock_batch_consumption','project_stock_batch_price_revision')
      AND e.column_name IS NULL) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='批次追溯迁移失败：已有表包含未约定字段';
  END IF;
  CREATE TEMPORARY TABLE ph2_batch_expected_index (
    table_name VARCHAR(64), index_name VARCHAR(64), columns_list VARCHAR(256), non_unique INT,
    PRIMARY KEY(table_name,index_name)
  );
  INSERT INTO ph2_batch_expected_index VALUES
    ('project_stock_batch', 'PRIMARY', 'id', 0),
    ('project_stock_batch', 'uk_stock_batch_source', 'tenant_id,source_type,source_id', 0),
    ('project_stock_batch', 'uk_stock_batch_ledger', 'tenant_id,stock_ledger_id', 0),
    ('project_stock_batch', 'idx_stock_batch_fifo', 'tenant_id,warehouse_id,material_id,inbound_time,id', 1),
    ('project_stock_batch', 'idx_stock_batch_purchase', 'tenant_id,purchase_plan_item_id,id', 1),
    ('project_stock_batch_consumption', 'PRIMARY', 'id', 0),
    ('project_stock_batch_consumption', 'uk_stock_batch_consumption', 'tenant_id,stock_ledger_id,batch_id', 0),
    ('project_stock_batch_consumption', 'idx_stock_batch_consumption_batch', 'tenant_id,batch_id,id', 1),
    ('project_stock_batch_consumption', 'idx_stock_batch_consumption_biz', 'tenant_id,biz_type,biz_id,biz_item_id,id', 1),
    ('project_stock_batch_price_revision', 'PRIMARY', 'id', 0),
    ('project_stock_batch_price_revision', 'uk_stock_batch_price_version', 'tenant_id,batch_id,version', 0),
    ('project_stock_batch_price_revision', 'uk_stock_batch_price_adjustment', 'tenant_id,batch_id,cost_adjustment_id', 0);
  SELECT MIN(CONCAT(e.table_name,'.',e.index_name)) INTO v_invalid
  FROM ph2_batch_expected_index e
  JOIN information_schema.TABLES t ON t.TABLE_SCHEMA=DATABASE() AND t.TABLE_NAME=e.table_name
  LEFT JOIN (
    SELECT TABLE_NAME,INDEX_NAME,MIN(NON_UNIQUE) non_unique,
      GROUP_CONCAT(COLUMN_NAME ORDER BY SEQ_IN_INDEX SEPARATOR ',') columns_list,
      SUM(SUB_PART IS NOT NULL) prefixes,MIN(IS_VISIBLE) visible,MIN(INDEX_TYPE) index_type
    FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME IN ('project_stock_batch','project_stock_batch_consumption','project_stock_batch_price_revision')
    GROUP BY TABLE_NAME,INDEX_NAME
  ) s ON s.TABLE_NAME=e.table_name AND s.INDEX_NAME=e.index_name
  WHERE s.INDEX_NAME IS NULL OR s.non_unique<>e.non_unique OR s.columns_list<>e.columns_list
    OR s.prefixes<>0 OR s.visible<>'YES' OR s.index_type<>'BTREE';
  IF v_invalid IS NOT NULL THEN
    SET v_error=CONCAT('批次追溯迁移失败：索引不兼容 ',v_invalid);
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT=v_error;
  END IF;
  IF EXISTS (SELECT 1 FROM information_schema.STATISTICS s
    LEFT JOIN ph2_batch_expected_index e ON e.table_name=s.TABLE_NAME AND e.index_name=s.INDEX_NAME
    WHERE s.TABLE_SCHEMA=DATABASE() AND s.NON_UNIQUE=0
      AND s.TABLE_NAME IN ('project_stock_batch','project_stock_batch_consumption','project_stock_batch_price_revision')
      AND e.index_name IS NULL) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='批次追溯迁移失败：存在未约定的额外唯一键';
  END IF;
  IF EXISTS (SELECT 1 FROM information_schema.REFERENTIAL_CONSTRAINTS WHERE CONSTRAINT_SCHEMA=DATABASE()
    AND TABLE_NAME IN ('project_stock_batch','project_stock_batch_consumption','project_stock_batch_price_revision')) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='批次追溯迁移失败：已有表含未约定物理外键';
  END IF;

  SET v_phase='新增缺失三表';
  CREATE TABLE IF NOT EXISTS project_stock_batch (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT 'ID',
    source_type VARCHAR(50) NOT NULL COMMENT '实际入库或初始确认来源类型',
    source_id BIGINT NOT NULL COMMENT '来源明细或初始确认ID',
    source_document_id BIGINT NULL COMMENT '来源主单或初始确认主ID',
    purchase_plan_item_id BIGINT NULL COMMENT '采购计划明细ID，仅采购来源',
    stock_ledger_id BIGINT NOT NULL COMMENT '原实际入库流水ID',
    warehouse_id BIGINT NOT NULL COMMENT '真实仓库ID',
    warehouse_code VARCHAR(64) NOT NULL COMMENT '仓库编码快照',
    warehouse_name VARCHAR(200) NOT NULL COMMENT '仓库名称快照',
    material_id BIGINT NOT NULL COMMENT '物料ID',
    material_code VARCHAR(64) NULL COMMENT '物料编码快照',
    material_name VARCHAR(255) NOT NULL COMMENT '物料名称快照',
    spec_model VARCHAR(200) NULL COMMENT '规格型号快照',
    unit VARCHAR(64) NULL COMMENT '单位快照',
    inbound_time DATETIME NOT NULL COMMENT '实际入库时间',
    inbound_qty DECIMAL(18,4) NOT NULL COMMENT '原始入库数量',
    remaining_qty DECIMAL(18,4) NOT NULL COMMENT '当前批次剩余数量',
    original_unit_price DECIMAL(24,8) NOT NULL COMMENT '原始入库单价',
    effective_unit_price DECIMAL(24,8) NOT NULL COMMENT '当前有效单价',
    price_version INT NOT NULL DEFAULT 0 COMMENT '当前价格版本，原始为0',
    creator VARCHAR(64) NULL DEFAULT '' COMMENT '创建者',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updater VARCHAR(64) NULL DEFAULT '' COMMENT '更新者',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted BIT(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
    tenant_id BIGINT NOT NULL DEFAULT 0 COMMENT '租户编号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_stock_batch_source (tenant_id, source_type, source_id),
    UNIQUE KEY uk_stock_batch_ledger (tenant_id, stock_ledger_id),
    KEY idx_stock_batch_fifo (tenant_id, warehouse_id, material_id, inbound_time, id),
    KEY idx_stock_batch_purchase (tenant_id, purchase_plan_item_id, id)
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='项目库存入库批次';

  CREATE TABLE IF NOT EXISTS project_stock_batch_consumption (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT 'ID',
    batch_id BIGINT NOT NULL COMMENT '实际耗用批次ID',
    stock_ledger_id BIGINT NOT NULL COMMENT '实际出库流水ID',
    biz_type VARCHAR(50) NOT NULL COMMENT '出库业务类型',
    biz_id BIGINT NOT NULL COMMENT '出库业务主单ID',
    biz_item_id BIGINT NOT NULL COMMENT '出库业务明细ID',
    qty DECIMAL(18,4) NOT NULL COMMENT '实际耗用数量',
    unit_price DECIMAL(24,8) NOT NULL COMMENT '耗用时原始单价',
    amount DECIMAL(42,12) NOT NULL COMMENT '耗用时完整乘积，汇总前不舍入',
    price_version INT NOT NULL COMMENT '耗用时价格版本',
    creator VARCHAR(64) NULL DEFAULT '' COMMENT '创建者',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    deleted BIT(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
    tenant_id BIGINT NOT NULL DEFAULT 0 COMMENT '租户编号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_stock_batch_consumption (tenant_id, stock_ledger_id, batch_id),
    KEY idx_stock_batch_consumption_batch (tenant_id, batch_id, id),
    KEY idx_stock_batch_consumption_biz (tenant_id, biz_type, biz_id, biz_item_id, id)
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='项目库存批次耗用原始事实';

  CREATE TABLE IF NOT EXISTS project_stock_batch_price_revision (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT 'ID',
    batch_id BIGINT NOT NULL COMMENT '库存批次ID',
    version INT NOT NULL COMMENT '价格修订版本，从1开始',
    cost_adjustment_id BIGINT NOT NULL COMMENT '真实成本调整单ID',
    before_unit_price DECIMAL(24,8) NOT NULL COMMENT '调整前有效单价',
    after_unit_price DECIMAL(24,8) NOT NULL COMMENT '调整后有效单价',
    reason VARCHAR(500) NOT NULL COMMENT '价格调整原因',
    creator VARCHAR(64) NULL DEFAULT '' COMMENT '创建者',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    deleted BIT(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
    tenant_id BIGINT NOT NULL DEFAULT 0 COMMENT '租户编号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_stock_batch_price_version (tenant_id, batch_id, version),
    UNIQUE KEY uk_stock_batch_price_adjustment (tenant_id, batch_id, cost_adjustment_id)
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='项目库存批次价格版本历史';
  DROP TEMPORARY TABLE ph2_batch_expected_column;
  DROP TEMPORARY TABLE ph2_batch_expected_index;
  SELECT RELEASE_LOCK('project_phase2_stock_batch_20261026') INTO v_release;
  SET v_lock=0;
  SELECT 'PH2-031 批次追溯迁移成功，历史业务数据未修改' AS result,
    3 AS checked_tables, 3-v_existing AS created_tables, v_existing AS preserved_tables, 0 AS failed_tables;
END$$
DELIMITER ;
CALL project_phase2_stock_batch_20261026();
DROP PROCEDURE project_phase2_stock_batch_20261026;

-- ===== 25 / 36 project_inbound_reversal_migration_20261027.sql =====
-- PH2-036 C1：只新增独立数量冲销申请表，不修改原单、库存或旧业务数据。
-- 本脚本不配置审批节点、不授予权限。共享库执行须在备份及脚本审核后单独授权。
-- 独立对象 project_inbound_reversal 的 enable_process/default_process_key 由实际审批配置办理；
-- 本迁移不插入对象配置数据，缺配置时提交明确拒绝，其他业务流程不受影响。
CREATE TABLE IF NOT EXISTS project_inbound_reversal (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT '每次冲销申请ID',
  source_type VARCHAR(64) NOT NULL COMMENT '原业务类型，沿用既有业务常量',
  source_document_id BIGINT NOT NULL COMMENT '原入库单ID',
  source_no VARCHAR(100) NOT NULL COMMENT '原入库单号快照',
  warehouse_id BIGINT NOT NULL COMMENT '实际仓库ID',
  project_id BIGINT NULL COMMENT '原单项目ID',
  request_key VARCHAR(100) COLLATE utf8mb4_bin NOT NULL COMMENT '同次提交幂等键，拒绝再申请使用新键',
  reason VARCHAR(500) NOT NULL COMMENT '本次冲销原因',
  applicant_user_id BIGINT NOT NULL COMMENT '申请人',
  submit_time DATETIME NOT NULL COMMENT '实际提交时间',
  process_definition_key VARCHAR(100) NOT NULL COMMENT '提交时实际流程key',
  process_instance_id VARCHAR(64) NULL COMMENT '真实流程实例，允许同事务启动时暂未绑定',
  approval_status VARCHAR(30) NOT NULL COMMENT 'processing/approved/rejected，通过与冲销同事务',
  decision_user_id BIGINT NULL COMMENT '实际审批操作人',
  decision_reason VARCHAR(500) NULL COMMENT '原始审批意见',
  decision_time DATETIME NULL COMMENT '实际处理时间',
  creator VARCHAR(64) NULL,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater VARCHAR(64) NULL,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted BIT(1) NOT NULL DEFAULT b'0',
  tenant_id BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (id),
  UNIQUE KEY uk_inbound_reversal_request (tenant_id, request_key),
  UNIQUE KEY uk_inbound_reversal_process (tenant_id, process_instance_id),
  KEY idx_inbound_reversal_source (tenant_id, source_type, source_document_id, approval_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='入库数量冲销独立申请';

-- ===== 26 / 36 project_purchase_inbound_company_migration_20261027.sql =====
-- PH2-029 A：只允许已验证公司采购入库使用空项目；不回填或改写任何历史记录。
-- 指定数据库执行；禁止 --force；共享库执行须另行授权。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS project_purchase_inbound_company_20261027;
DELIMITER $$
CREATE PROCEDURE project_purchase_inbound_company_20261027()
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
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '公司采购入库迁移失败：未选择数据库';
  END IF;
  SELECT GET_LOCK('project_purchase_inbound_company_20261027', 0) INTO v_lock;
  IF v_lock IS NULL OR v_lock <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '公司采购入库迁移失败：已有迁移或回退正在执行';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='project_purchase_inbound' AND TABLE_TYPE='BASE TABLE' AND ENGINE='InnoDB') <> 1
    OR (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='project_purchase_inbound' AND COLUMN_NAME='project_id'
      AND COLUMN_TYPE='bigint' AND IS_NULLABLE IN ('YES','NO') AND COLUMN_DEFAULT IS NULL
      AND EXTRA='' AND COLUMN_COMMENT='') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '公司采购入库迁移失败：原入库表或项目列结构不符合约定';
  END IF;
  IF EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='project_purchase_inbound' AND COLUMN_NAME='project_id' AND IS_NULLABLE='NO') THEN
    ALTER TABLE project_purchase_inbound MODIFY COLUMN project_id BIGINT NULL DEFAULT NULL;
  END IF;
  SELECT RELEASE_LOCK('project_purchase_inbound_company_20261027') INTO v_release;
  SET v_lock=0;
END$$
DELIMITER ;
CALL project_purchase_inbound_company_20261027();
DROP PROCEDURE project_purchase_inbound_company_20261027;
SELECT '公司采购入库项目列已核对为可空；历史项目、数量、单价和金额未改写' AS result;

-- ===== 27 / 36 project_material_requisition_company_migration_20261028.sql =====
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

-- ===== 28 / 36 project_phase2_product_inbound_precision_20261029.sql =====
-- PH2-036 D：仅扩验收入库来源价额精度；旧数据不改写，MySQL 8，备份并单独授权后执行。
-- DDL隐式提交；禁止mysql --force。失败先核对，不自动回退或降精度。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS ph2_036_product_inbound_precision_20261029;
DELIMITER $$
CREATE PROCEDURE ph2_036_product_inbound_precision_20261029()
BEGIN
    DECLARE v_lock INT DEFAULT 0;
    DECLARE v_changed INT DEFAULT 0;
    DECLARE v_prepared BOOLEAN DEFAULT FALSE;
    DECLARE v_price_comment TEXT;
    DECLARE v_amount_comment TEXT;
    DECLARE v_message TEXT;
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        GET DIAGNOSTICS CONDITION 1 v_message = MESSAGE_TEXT;
        IF v_prepared THEN DEALLOCATE PREPARE ph2_inbound_precision; END IF;
        IF v_lock = 1 THEN DO RELEASE_LOCK('ph2_036_product_inbound_precision_20261029'); END IF;
        IF v_message LIKE '验收入库精度迁移失败：%' THEN RESIGNAL;
        ELSE
            SET v_message = LEFT(CONCAT('验收入库精度迁移失败：数据库执行异常：',v_message),128);
            RESIGNAL SET MESSAGE_TEXT = v_message;
        END IF;
    END;
    IF DATABASE() IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='验收入库精度迁移失败：未选择数据库';
    END IF;
    SELECT GET_LOCK('ph2_036_product_inbound_precision_20261029',0) INTO v_lock;
    IF v_lock IS NULL OR v_lock<>1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='验收入库精度迁移失败：已有迁移正在执行';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE()
        AND TABLE_NAME='project_product_inbound_item' AND TABLE_TYPE='BASE TABLE' AND ENGINE='InnoDB') THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='验收入库精度迁移失败：验收入库明细基础表不存在或引擎不符';
    END IF;
    -- 两列全部通过后再一次ALTER；不接受中间任意精度、可空、非零默认或生成列。
    IF (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
        AND TABLE_NAME='project_product_inbound_item' AND IS_NULLABLE='NO' AND EXTRA=''
        AND COLUMN_DEFAULT IS NOT NULL AND CAST(COLUMN_DEFAULT AS DECIMAL(42,12))=0
        AND ((COLUMN_NAME='unit_price' AND COLUMN_TYPE IN('decimal(18,2)','decimal(24,8)'))
          OR (COLUMN_NAME='amount' AND COLUMN_TYPE IN('decimal(18,2)','decimal(42,12)'))))<>2 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='验收入库精度迁移失败：字段精度或属性不兼容';
    END IF;
    SELECT COLUMN_COMMENT INTO v_price_comment FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='project_product_inbound_item' AND COLUMN_NAME='unit_price';
    SELECT COLUMN_COMMENT INTO v_amount_comment FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='project_product_inbound_item' AND COLUMN_NAME='amount';
    IF EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
        AND TABLE_NAME='project_product_inbound_item' AND COLUMN_NAME IN('unit_price','amount') AND COLUMN_TYPE='decimal(18,2)') THEN
        SET @ph2_inbound_precision_sql=CONCAT('ALTER TABLE project_product_inbound_item ',
            'MODIFY unit_price DECIMAL(24,8) NOT NULL DEFAULT 0 COMMENT ',QUOTE(v_price_comment),
            ', MODIFY amount DECIMAL(42,12) NOT NULL DEFAULT 0 COMMENT ',QUOTE(v_amount_comment));
        PREPARE ph2_inbound_precision FROM @ph2_inbound_precision_sql;
        SET v_prepared=TRUE;
        EXECUTE ph2_inbound_precision;
        DEALLOCATE PREPARE ph2_inbound_precision;
        SET v_prepared=FALSE;
        SET @ph2_inbound_precision_sql=NULL;
        SET v_changed=1;
    END IF;
    IF (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
        AND TABLE_NAME='project_product_inbound_item'
        AND ((COLUMN_NAME='unit_price' AND COLUMN_TYPE='decimal(24,8)')
          OR (COLUMN_NAME='amount' AND COLUMN_TYPE='decimal(42,12)')))<>2 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='验收入库精度迁移失败：目标精度核验不通过';
    END IF;
    DO RELEASE_LOCK('ph2_036_product_inbound_precision_20261029');
    SELECT v_changed AS altered_tables, 0 AS rewritten_business_rows;
END$$
DELIMITER ;
CALL ph2_036_product_inbound_precision_20261029();
DROP PROCEDURE ph2_036_product_inbound_precision_20261029;
SELECT '验收入库精度迁移完成：来源单价8位、计算金额12位，未改写旧业务数据' AS result;

-- ===== 29 / 36 project_stock_cost_adjustment_migration_20261029.sql =====
-- PH2-034 A1：仅新增三张记录表；不改原表/原记录，不执行价格生效。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS project_stock_cost_adjustment_20261029;
DELIMITER $$
CREATE PROCEDURE project_stock_cost_adjustment_20261029()
BEGIN
  DECLARE v_lock INT DEFAULT 0;
  DECLARE v_release INT;
  DECLARE v_existing INT DEFAULT 0;
  DECLARE v_error VARCHAR(128);
  DECLARE v_phase VARCHAR(24) DEFAULT '前置检查';
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    GET DIAGNOSTICS CONDITION 1 v_error = MESSAGE_TEXT;
    DROP TEMPORARY TABLE IF EXISTS ph2034_columns,ph2034_indexes,ph2034_checks;
    IF v_lock = 1 THEN SELECT RELEASE_LOCK('project_stock_cost_adjustment_20261029') INTO v_release; END IF;
    SELECT CONCAT('库存成本调整迁移失败：',v_phase) AS result,3 AS planned_tables,v_existing AS existing_tables,v_error AS reason;
    RESIGNAL;
  END;
  IF DATABASE() IS NULL THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存成本调整迁移失败：未选择数据库'; END IF;
  SELECT GET_LOCK('project_stock_cost_adjustment_20261029',0) INTO v_lock;
  IF v_lock IS NULL OR v_lock <> 1 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存成本调整迁移失败：已有迁移在执行'; END IF;
  IF (SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME IN ('project_stock_batch','project_stock_batch_consumption','project_stock_batch_price_revision','project_stock_ledger','project_purchase_inbound','project_purchase_inbound_item','project_material_requisition','project_cost_ledger','project_company_cost','project_operation_log') AND TABLE_TYPE='BASE TABLE' AND ENGINE='InnoDB') <> 10 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存成本调整迁移失败：依赖表缺失或引擎不符';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME IN ('project_stock_batch','project_stock_batch_consumption','project_stock_batch_price_revision','project_stock_ledger','project_purchase_inbound','project_purchase_inbound_item','project_material_requisition','project_cost_ledger','project_company_cost','project_operation_log') AND COLUMN_NAME IN ('id','tenant_id') AND COLUMN_TYPE='bigint' AND IS_NULLABLE='NO') <> 20 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存成本调整迁移失败：依赖主键或租户列不符';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='project_stock_batch' AND IS_NULLABLE='NO' AND ((COLUMN_NAME IN ('inbound_qty','remaining_qty') AND COLUMN_TYPE='decimal(18,4)') OR (COLUMN_NAME IN ('original_unit_price','effective_unit_price') AND COLUMN_TYPE='decimal(24,8)') OR (COLUMN_NAME='price_version' AND COLUMN_TYPE='int'))) <> 5 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存成本调整迁移失败：原批次数量价格版本结构不符';
  END IF;
  SELECT COUNT(*) INTO v_existing FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME IN ('project_stock_cost_adjustment','project_stock_cost_voucher','project_stock_cost_impact');
  IF EXISTS(SELECT 1 FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME IN ('project_stock_cost_adjustment','project_stock_cost_voucher','project_stock_cost_impact') AND (TABLE_TYPE<>'BASE TABLE' OR ENGINE<>'InnoDB' OR TABLE_COLLATION<>'utf8mb4_unicode_ci')) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存成本调整迁移失败：既有新表引擎或字符集不符';
  END IF;
  CREATE TEMPORARY TABLE ph2034_columns(table_name VARCHAR(64),column_name VARCHAR(64),column_type VARCHAR(64),nullable VARCHAR(3),default_value VARCHAR(64) NULL,extra VARCHAR(64),collation_name VARCHAR(64) NULL,PRIMARY KEY(table_name,column_name));
  INSERT INTO ph2034_columns VALUES
('project_stock_cost_adjustment','id','bigint','NO',NULL,'auto_increment',NULL),
('project_stock_cost_adjustment','adjustment_no','varchar(64)','NO',NULL,'','utf8mb4_bin'),
('project_stock_cost_adjustment','request_key','varchar(64)','NO',NULL,'','utf8mb4_bin'),
('project_stock_cost_adjustment','source_document_id','bigint','NO',NULL,'',NULL),
('project_stock_cost_adjustment','source_document_no','varchar(64)','NO',NULL,'','utf8mb4_unicode_ci'),
('project_stock_cost_adjustment','source_item_id','bigint','NO',NULL,'',NULL),
('project_stock_cost_adjustment','purchase_plan_item_id','bigint','NO',NULL,'',NULL),
('project_stock_cost_adjustment','batch_id','bigint','NO',NULL,'',NULL),
('project_stock_cost_adjustment','warehouse_id','bigint','NO',NULL,'',NULL),
('project_stock_cost_adjustment','warehouse_code','varchar(64)','YES',NULL,'','utf8mb4_unicode_ci'),
('project_stock_cost_adjustment','warehouse_name','varchar(200)','NO',NULL,'','utf8mb4_unicode_ci'),
('project_stock_cost_adjustment','material_id','bigint','NO',NULL,'',NULL),
('project_stock_cost_adjustment','material_code','varchar(64)','YES',NULL,'','utf8mb4_unicode_ci'),
('project_stock_cost_adjustment','material_name','varchar(255)','NO',NULL,'','utf8mb4_unicode_ci'),
('project_stock_cost_adjustment','spec_model','varchar(200)','YES',NULL,'','utf8mb4_unicode_ci'),
('project_stock_cost_adjustment','unit','varchar(64)','YES',NULL,'','utf8mb4_unicode_ci'),
('project_stock_cost_adjustment','inbound_qty','decimal(18,4)','NO',NULL,'',NULL),
('project_stock_cost_adjustment','original_unit_price','decimal(24,8)','NO',NULL,'',NULL),
('project_stock_cost_adjustment','target_unit_price','decimal(24,8)','NO',NULL,'',NULL),
('project_stock_cost_adjustment','reason','varchar(1000)','NO',NULL,'','utf8mb4_unicode_ci'),
('project_stock_cost_adjustment','status','varchar(32)','NO',NULL,'','utf8mb4_unicode_ci'),
('project_stock_cost_adjustment','check_round','int','NO','0','',NULL),
('project_stock_cost_adjustment','checked_price_version','int','YES',NULL,'',NULL),
('project_stock_cost_adjustment','checked_unit_price','decimal(24,8)','YES',NULL,'',NULL),
('project_stock_cost_adjustment','checker_user_id','bigint','YES',NULL,'',NULL),
('project_stock_cost_adjustment','check_time','datetime','YES',NULL,'',NULL),
('project_stock_cost_adjustment','applicant_user_id','bigint','NO',NULL,'',NULL),
('project_stock_cost_adjustment','submit_time','datetime','YES',NULL,'',NULL),
('project_stock_cost_adjustment','finance_user_id','bigint','YES',NULL,'',NULL),
('project_stock_cost_adjustment','finance_time','datetime','YES',NULL,'',NULL),
('project_stock_cost_adjustment','decision_reason','varchar(1000)','YES',NULL,'','utf8mb4_unicode_ci'),
('project_stock_cost_adjustment','process_definition_key','varchar(128)','YES',NULL,'','utf8mb4_unicode_ci'),
('project_stock_cost_adjustment','process_instance_id','varchar(64)','YES',NULL,'','utf8mb4_unicode_ci'),
('project_stock_cost_adjustment','before_unit_price','decimal(24,8)','YES',NULL,'',NULL),
('project_stock_cost_adjustment','before_amount','decimal(42,12)','YES',NULL,'',NULL),
('project_stock_cost_adjustment','after_amount','decimal(42,12)','YES',NULL,'',NULL),
('project_stock_cost_adjustment','difference_amount','decimal(42,12)','YES',NULL,'',NULL),
('project_stock_cost_adjustment','remaining_qty','decimal(18,4)','YES',NULL,'',NULL),
('project_stock_cost_adjustment','before_remaining_amount','decimal(42,12)','YES',NULL,'',NULL),
('project_stock_cost_adjustment','after_remaining_amount','decimal(42,12)','YES',NULL,'',NULL),
('project_stock_cost_adjustment','creator','varchar(64)','YES','','','utf8mb4_unicode_ci'),
('project_stock_cost_adjustment','create_time','datetime','NO','current_timestamp','',NULL),
('project_stock_cost_adjustment','updater','varchar(64)','YES','','','utf8mb4_unicode_ci'),
('project_stock_cost_adjustment','update_time','datetime','NO','current_timestamp','on update current_timestamp',NULL),
('project_stock_cost_adjustment','deleted','bit(1)','NO','b''0''','',NULL),
('project_stock_cost_adjustment','tenant_id','bigint','NO',NULL,'',NULL),
('project_stock_cost_voucher','id','bigint','NO',NULL,'auto_increment',NULL),
('project_stock_cost_voucher','adjustment_id','bigint','NO',NULL,'',NULL),
('project_stock_cost_voucher','voucher_no','varchar(64)','NO',NULL,'','utf8mb4_bin'),
('project_stock_cost_voucher','voucher_type','varchar(8)','NO',NULL,'','utf8mb4_bin'),
('project_stock_cost_voucher','source_document_id','bigint','NO',NULL,'',NULL),
('project_stock_cost_voucher','source_document_no','varchar(64)','NO',NULL,'','utf8mb4_unicode_ci'),
('project_stock_cost_voucher','source_item_id','bigint','NO',NULL,'',NULL),
('project_stock_cost_voucher','batch_id','bigint','NO',NULL,'',NULL),
('project_stock_cost_voucher','quantity','decimal(18,4)','NO',NULL,'',NULL),
('project_stock_cost_voucher','unit_price','decimal(24,8)','NO',NULL,'',NULL),
('project_stock_cost_voucher','amount','decimal(42,12)','NO',NULL,'',NULL),
('project_stock_cost_voucher','operator_user_id','bigint','NO',NULL,'',NULL),
('project_stock_cost_voucher','operate_time','datetime','NO',NULL,'',NULL),
('project_stock_cost_voucher','creator','varchar(64)','YES','','','utf8mb4_unicode_ci'),
('project_stock_cost_voucher','create_time','datetime','NO','current_timestamp','',NULL),
('project_stock_cost_voucher','deleted','bit(1)','NO','b''0''','',NULL),
('project_stock_cost_voucher','tenant_id','bigint','NO',NULL,'',NULL),
('project_stock_cost_impact','id','bigint','NO',NULL,'auto_increment',NULL),
('project_stock_cost_impact','adjustment_id','bigint','NO',NULL,'',NULL),
('project_stock_cost_impact','requisition_id','bigint','NO',NULL,'',NULL),
('project_stock_cost_impact','requisition_no','varchar(64)','NO',NULL,'','utf8mb4_unicode_ci'),
('project_stock_cost_impact','owner_type','varchar(16)','NO',NULL,'','utf8mb4_unicode_ci'),
('project_stock_cost_impact','project_id','bigint','YES',NULL,'',NULL),
('project_stock_cost_impact','cost_ledger_id','bigint','NO',NULL,'',NULL),
('project_stock_cost_impact','source_type','varchar(32)','NO',NULL,'','utf8mb4_bin'),
('project_stock_cost_impact','source_id','bigint','NO',NULL,'',NULL),
('project_stock_cost_impact','occur_date','date','NO',NULL,'',NULL),
('project_stock_cost_impact','consumed_qty','decimal(18,4)','NO',NULL,'',NULL),
('project_stock_cost_impact','before_calculation_amount','decimal(42,12)','NO',NULL,'',NULL),
('project_stock_cost_impact','after_calculation_amount','decimal(42,12)','NO',NULL,'',NULL),
('project_stock_cost_impact','before_amount','decimal(18,2)','NO',NULL,'',NULL),
('project_stock_cost_impact','after_amount','decimal(18,2)','NO',NULL,'',NULL),
('project_stock_cost_impact','difference_amount','decimal(18,2)','NO',NULL,'',NULL),
('project_stock_cost_impact','operator_user_id','bigint','NO',NULL,'',NULL),
('project_stock_cost_impact','operate_time','datetime','NO',NULL,'',NULL),
('project_stock_cost_impact','creator','varchar(64)','YES','','','utf8mb4_unicode_ci'),
('project_stock_cost_impact','create_time','datetime','NO','current_timestamp','',NULL),
('project_stock_cost_impact','deleted','bit(1)','NO','b''0''','',NULL),
('project_stock_cost_impact','tenant_id','bigint','NO',NULL,'',NULL);
  IF EXISTS(SELECT 1 FROM ph2034_columns e JOIN information_schema.TABLES t ON t.TABLE_SCHEMA=DATABASE() AND t.TABLE_NAME=e.table_name LEFT JOIN information_schema.COLUMNS c ON c.TABLE_SCHEMA=DATABASE() AND c.TABLE_NAME=e.table_name AND c.COLUMN_NAME=e.column_name WHERE c.COLUMN_NAME IS NULL OR c.COLUMN_TYPE<>e.column_type OR c.IS_NULLABLE<>e.nullable OR NOT (LOWER(REPLACE(c.COLUMN_DEFAULT,'()','')) <=> e.default_value) OR TRIM(REPLACE(REPLACE(LOWER(c.EXTRA),'default_generated',''),'()',''))<>e.extra OR NOT(c.COLLATION_NAME <=> e.collation_name))
 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存成本调整迁移失败：既有新表列类型、空值或默认值不符';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.COLUMNS c LEFT JOIN ph2034_columns e ON e.table_name=c.TABLE_NAME AND e.column_name=c.COLUMN_NAME WHERE c.TABLE_SCHEMA=DATABASE() AND c.TABLE_NAME IN ('project_stock_cost_adjustment','project_stock_cost_voucher','project_stock_cost_impact') AND e.column_name IS NULL) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存成本调整迁移失败：既有新表列类型、空值或默认值不符';
  END IF;
  CREATE TEMPORARY TABLE ph2034_indexes(table_name VARCHAR(64),index_name VARCHAR(64),columns_list VARCHAR(255),non_unique INT,PRIMARY KEY(table_name,index_name));
  INSERT INTO ph2034_indexes VALUES
('project_stock_cost_adjustment','PRIMARY','id',0),
('project_stock_cost_adjustment','uk_stock_cost_no','tenant_id,adjustment_no',0),
('project_stock_cost_adjustment','uk_stock_cost_request','tenant_id,request_key',0),
('project_stock_cost_adjustment','idx_stock_cost_batch','tenant_id,batch_id,id',1),
('project_stock_cost_adjustment','idx_stock_cost_status','tenant_id,status,id',1),
('project_stock_cost_voucher','PRIMARY','id',0),
('project_stock_cost_voucher','uk_stock_cost_voucher_kind','tenant_id,adjustment_id,voucher_type',0),
('project_stock_cost_voucher','uk_stock_cost_voucher_no','tenant_id,voucher_no',0),
('project_stock_cost_impact','PRIMARY','id',0),
('project_stock_cost_impact','uk_stock_cost_impact_source','tenant_id,adjustment_id,source_type,source_id',0),
('project_stock_cost_impact','idx_stock_cost_impact_requisition','tenant_id,requisition_id,id',1);
  IF EXISTS(SELECT 1 FROM ph2034_indexes e JOIN information_schema.TABLES t ON t.TABLE_SCHEMA=DATABASE() AND t.TABLE_NAME=e.table_name LEFT JOIN (SELECT TABLE_NAME,INDEX_NAME,GROUP_CONCAT(COLUMN_NAME ORDER BY SEQ_IN_INDEX) AS names,MIN(NON_UNIQUE) AS nu,MAX(SUB_PART IS NOT NULL OR INDEX_TYPE<>'BTREE' OR IS_VISIBLE<>'YES') AS bad FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE() GROUP BY TABLE_NAME,INDEX_NAME) s ON s.TABLE_NAME=e.table_name AND s.INDEX_NAME=e.index_name WHERE s.INDEX_NAME IS NULL OR s.names<>e.columns_list OR s.nu<>e.non_unique OR s.bad<>0)
 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存成本调整迁移失败：既有新表索引或租户唯一键不符';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.STATISTICS s LEFT JOIN ph2034_indexes e ON e.table_name=s.TABLE_NAME AND e.index_name=s.INDEX_NAME WHERE s.TABLE_SCHEMA=DATABASE() AND s.TABLE_NAME IN ('project_stock_cost_adjustment','project_stock_cost_voucher','project_stock_cost_impact') AND s.NON_UNIQUE=0 AND e.index_name IS NULL) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存成本调整迁移失败：既有新表索引或租户唯一键不符';
  END IF;
  CREATE TEMPORARY TABLE ph2034_checks(table_name VARCHAR(64),constraint_name VARCHAR(64),clause TEXT,PRIMARY KEY(table_name,constraint_name));
  INSERT INTO ph2034_checks VALUES
('project_stock_cost_adjustment','ck_stock_cost_target','((target_unit_price>0)and(original_unit_price>=0)and(inbound_qty>0))'),
('project_stock_cost_adjustment','ck_stock_cost_state','((check_round>=0)and(statusin(''draft'',''warehouse_pending'',''finance_pending'',''posted'',''rejected'')))'),
('project_stock_cost_voucher','ck_stock_cost_voucher_value','((amount=(quantity*unit_price))and(((voucher_type=''RED'')and(quantity<0)and(unit_price>=0))or((voucher_type=''BLUE'')and(quantity>0)and(unit_price>0))))'),
('project_stock_cost_impact','ck_stock_cost_impact_owner','(((owner_type=''project'')and(project_idisnotnull)and(source_type=''material_requisition''))or((owner_type=''company'')and(project_idisnull)and(source_type=''MATERIAL_REQUISITION'')))'),
('project_stock_cost_impact','ck_stock_cost_impact_amount','((consumed_qty>0)and(before_calculation_amount>=0)and(after_calculation_amount>=0)and(before_amount>=0)and(after_amount>=0)and(difference_amount=(after_amount-before_amount)))');
  IF EXISTS(SELECT 1 FROM ph2034_checks e JOIN information_schema.TABLES t ON t.TABLE_SCHEMA=DATABASE() AND t.TABLE_NAME=e.table_name LEFT JOIN information_schema.TABLE_CONSTRAINTS tc ON tc.CONSTRAINT_SCHEMA=DATABASE() AND tc.TABLE_NAME=e.table_name AND tc.CONSTRAINT_NAME=e.constraint_name AND tc.CONSTRAINT_TYPE='CHECK' LEFT JOIN information_schema.CHECK_CONSTRAINTS c ON c.CONSTRAINT_SCHEMA=DATABASE() AND c.CONSTRAINT_NAME=e.constraint_name WHERE c.CONSTRAINT_NAME IS NULL OR tc.ENFORCED<>'YES' OR BINARY REPLACE(REPLACE(REPLACE(REPLACE(c.CHECK_CLAUSE,'_utf8mb4',''),'`',''),' ',''),CHAR(92),'')<>BINARY e.clause)
 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存成本调整迁移失败：既有新表校验约束不符';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.TABLE_CONSTRAINTS tc LEFT JOIN ph2034_checks e ON e.table_name=tc.TABLE_NAME AND e.constraint_name=tc.CONSTRAINT_NAME WHERE tc.CONSTRAINT_SCHEMA=DATABASE() AND tc.TABLE_NAME IN ('project_stock_cost_adjustment','project_stock_cost_voucher','project_stock_cost_impact') AND (tc.CONSTRAINT_TYPE='FOREIGN KEY' OR (tc.CONSTRAINT_TYPE='CHECK' AND e.constraint_name IS NULL))) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存成本调整迁移失败：既有新表校验约束不符';
  END IF;
  SET v_phase='创建记录表';
CREATE TABLE IF NOT EXISTS project_stock_cost_adjustment (
  id BIGINT NOT NULL AUTO_INCREMENT,
  adjustment_no VARCHAR(64) COLLATE utf8mb4_bin NOT NULL,
  request_key VARCHAR(64) COLLATE utf8mb4_bin NOT NULL,
  source_document_id BIGINT NOT NULL,
  source_document_no VARCHAR(64) NOT NULL,
  source_item_id BIGINT NOT NULL,
  purchase_plan_item_id BIGINT NOT NULL,
  batch_id BIGINT NOT NULL,
  warehouse_id BIGINT NOT NULL,
  warehouse_code VARCHAR(64) NULL,
  warehouse_name VARCHAR(200) NOT NULL,
  material_id BIGINT NOT NULL,
  material_code VARCHAR(64) NULL,
  material_name VARCHAR(255) NOT NULL,
  spec_model VARCHAR(200) NULL,
  unit VARCHAR(64) NULL,
  inbound_qty DECIMAL(18,4) NOT NULL COMMENT '完整原入库量；本申请调整数量等于此值',
  original_unit_price DECIMAL(24,8) NOT NULL,
  target_unit_price DECIMAL(24,8) NOT NULL,
  reason VARCHAR(1000) NOT NULL,
  status VARCHAR(32) NOT NULL,
  check_round INT NOT NULL DEFAULT 0,
  checked_price_version INT NULL,
  checked_unit_price DECIMAL(24,8) NULL,
  checker_user_id BIGINT NULL,
  check_time DATETIME NULL,
  applicant_user_id BIGINT NOT NULL,
  submit_time DATETIME NULL,
  finance_user_id BIGINT NULL,
  finance_time DATETIME NULL,
  decision_reason VARCHAR(1000) NULL,
  process_definition_key VARCHAR(128) NULL,
  process_instance_id VARCHAR(64) NULL,
  before_unit_price DECIMAL(24,8) NULL,
  before_amount DECIMAL(42,12) NULL,
  after_amount DECIMAL(42,12) NULL,
  difference_amount DECIMAL(42,12) NULL,
  remaining_qty DECIMAL(18,4) NULL,
  before_remaining_amount DECIMAL(42,12) NULL,
  after_remaining_amount DECIMAL(42,12) NULL,
  creator VARCHAR(64) NULL DEFAULT '',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater VARCHAR(64) NULL DEFAULT '',
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted BIT(1) NOT NULL DEFAULT b'0',
  tenant_id BIGINT NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_stock_cost_no (tenant_id,adjustment_no),
  UNIQUE KEY uk_stock_cost_request (tenant_id,request_key),
  KEY idx_stock_cost_batch (tenant_id,batch_id,id),
  KEY idx_stock_cost_status (tenant_id,status,id),
  CONSTRAINT ck_stock_cost_target CHECK (target_unit_price > 0 AND original_unit_price >= 0 AND inbound_qty > 0),
  CONSTRAINT ck_stock_cost_state CHECK (check_round >= 0 AND status IN ('draft','warehouse_pending','finance_pending','posted','rejected'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='库存成本调整申请：一单一原采购入库批次，未发生事实保留NULL';

CREATE TABLE IF NOT EXISTS project_stock_cost_voucher (
  id BIGINT NOT NULL AUTO_INCREMENT,
  adjustment_id BIGINT NOT NULL,
  voucher_no VARCHAR(64) COLLATE utf8mb4_bin NOT NULL,
  voucher_type VARCHAR(8) COLLATE utf8mb4_bin NOT NULL,
  source_document_id BIGINT NOT NULL,
  source_document_no VARCHAR(64) NOT NULL,
  source_item_id BIGINT NOT NULL,
  batch_id BIGINT NOT NULL,
  quantity DECIMAL(18,4) NOT NULL COMMENT 'RED为负、BLUE为正；仅计价数量',
  unit_price DECIMAL(24,8) NOT NULL COMMENT 'RED允许原有效价为0，BLUE必须大于0',
  amount DECIMAL(42,12) NOT NULL COMMENT '带符号完整乘积quantity×unitPrice',
  operator_user_id BIGINT NOT NULL,
  operate_time DATETIME NOT NULL,
  creator VARCHAR(64) NULL DEFAULT '',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted BIT(1) NOT NULL DEFAULT b'0',
  tenant_id BIGINT NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_stock_cost_voucher_kind (tenant_id,adjustment_id,voucher_type),
  UNIQUE KEY uk_stock_cost_voucher_no (tenant_id,voucher_no),
  CONSTRAINT ck_stock_cost_voucher_value CHECK (amount = quantity * unit_price AND ((voucher_type = 'RED' AND quantity < 0 AND unit_price >= 0) OR (voucher_type = 'BLUE' AND quantity > 0 AND unit_price > 0)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='红蓝计价事实：数量为带符号计价数量，不产生实物收发';

CREATE TABLE IF NOT EXISTS project_stock_cost_impact (
  id BIGINT NOT NULL AUTO_INCREMENT,
  adjustment_id BIGINT NOT NULL,
  requisition_id BIGINT NOT NULL,
  requisition_no VARCHAR(64) NOT NULL,
  owner_type VARCHAR(16) NOT NULL,
  project_id BIGINT NULL,
  cost_ledger_id BIGINT NOT NULL,
  source_type VARCHAR(32) COLLATE utf8mb4_bin NOT NULL,
  source_id BIGINT NOT NULL,
  occur_date DATE NOT NULL,
  consumed_qty DECIMAL(18,4) NOT NULL COMMENT '该原领料耗用本次调整批次的数量',
  before_calculation_amount DECIMAL(42,12) NOT NULL COMMENT '原领料整单完整计算金额，包含其它批次',
  after_calculation_amount DECIMAL(42,12) NOT NULL COMMENT '调整后原领料整单完整计算金额，包含其它批次',
  before_amount DECIMAL(18,2) NOT NULL,
  after_amount DECIMAL(18,2) NOT NULL,
  difference_amount DECIMAL(18,2) NOT NULL,
  operator_user_id BIGINT NOT NULL,
  operate_time DATETIME NOT NULL,
  creator VARCHAR(64) NULL DEFAULT '',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted BIT(1) NOT NULL DEFAULT b'0',
  tenant_id BIGINT NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_stock_cost_impact_source (tenant_id,adjustment_id,source_type,source_id),
  KEY idx_stock_cost_impact_requisition (tenant_id,requisition_id,id),
  CONSTRAINT ck_stock_cost_impact_owner CHECK ((owner_type = 'project' AND project_id IS NOT NULL AND source_type = 'material_requisition') OR (owner_type = 'company' AND project_id IS NULL AND source_type = 'MATERIAL_REQUISITION')),
  CONSTRAINT ck_stock_cost_impact_amount CHECK (consumed_qty > 0 AND before_calculation_amount >= 0 AND after_calculation_amount >= 0 AND before_amount >= 0 AND after_amount >= 0 AND difference_amount = after_amount - before_amount)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='调整影响审计：不加入有效成本合计，原发生日期不变';

  DROP TEMPORARY TABLE ph2034_columns,ph2034_indexes,ph2034_checks;
  SELECT RELEASE_LOCK('project_stock_cost_adjustment_20261029') INTO v_release;
  SELECT '库存成本调整迁移成功' AS result,3 AS planned_tables,v_existing AS existing_tables,3-v_existing AS created_tables;
END$$
DELIMITER ;
CALL project_stock_cost_adjustment_20261029();
DROP PROCEDURE project_stock_cost_adjustment_20261029;

-- ===== 30 / 36 project_contract_customer_migration_20261103.sql =====
-- PH2-082: optional contract customer; no historical customer inference or data updates.
ALTER TABLE `project_contract`
  ADD COLUMN `customer_id` BIGINT NULL COMMENT '客户编号（选填）' AFTER `contract_no`,
  ADD INDEX `idx_contract_customer` (`tenant_id`, `customer_id`, `deleted`, `id`);

-- ===== 31 / 36 project_phase2_named_stock_initialization_20261104.sql =====
-- PH2-035: 名称建档初始化、仓库单价配置及未定价成品事实。
-- 审核并取得具体共享库迁移授权后执行；先备份。禁止 --force；不更新旧业务价格、数量、单据或仓库分类。
SET NAMES utf8mb4;
SET @ph2035_flag_ddl = IF(
  (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_warehouse' AND column_name='initial_price_required')=0,
  'ALTER TABLE project_warehouse ADD COLUMN initial_price_required BIT(1) NOT NULL DEFAULT b''1'' COMMENT ''初始单价是否必填，旧仓保持必填'' AFTER name',
  'SELECT 1');
PREPARE ph2035_flag_stmt FROM @ph2035_flag_ddl;
EXECUTE ph2035_flag_stmt;
DEALLOCATE PREPARE ph2035_flag_stmt;
ALTER TABLE project_stock_batch
  MODIFY original_unit_price DECIMAL(24,8) NULL COMMENT '原始入库单价，NULL未定价',
  MODIFY effective_unit_price DECIMAL(24,8) NULL COMMENT '当前有效单价，NULL未定价';
ALTER TABLE project_stock_ledger
  MODIFY unit_price DECIMAL(24,8) NULL DEFAULT NULL COMMENT '单价，NULL未定价',
  MODIFY amount DECIMAL(42,12) NULL DEFAULT NULL COMMENT '金额，NULL未定价';
ALTER TABLE project_stock_batch_consumption
  MODIFY unit_price DECIMAL(24,8) NULL COMMENT '耗用时单价，成品可未定价',
  MODIFY amount DECIMAL(42,12) NULL COMMENT '耗用时完整金额，NULL未定价';

-- ===== 32 / 36 project_purchase_pricing_precision_20261104.sql =====
-- PH2-087：本机共享库须完整备份并获授权后执行。仅扩三列，不改旧业务值。
-- MySQL 8；DDL隐式提交，失败停止，禁止 --force 或自动降精度回滚。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS ph2_087_purchase_precision;
DELIMITER $$
CREATE PROCEDURE ph2_087_purchase_precision()
BEGIN
    DECLARE v_lock INT DEFAULT 0;
    DECLARE v_prepared BOOLEAN DEFAULT FALSE;
    DECLARE v_plan_comment TEXT;
    DECLARE v_price_comment TEXT;
    DECLARE v_amount_comment TEXT;
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        IF v_prepared THEN DEALLOCATE PREPARE precision_stmt; END IF;
        IF v_lock=1 THEN DO RELEASE_LOCK('ph2_087_purchase_precision'); END IF;
        RESIGNAL;
    END;
    SELECT GET_LOCK('ph2_087_purchase_precision',0) INTO v_lock;
    IF v_lock IS NULL OR v_lock<>1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='采购精度迁移失败：已有迁移执行中';
    END IF;
    IF (SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE()
        AND TABLE_NAME IN('project_plan_purchase_item','project_purchase_inbound_item')
        AND TABLE_TYPE='BASE TABLE' AND ENGINE='InnoDB')<>2 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='采购精度迁移失败：来源表缺失或引擎不符';
    END IF;
    IF (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
        AND EXTRA='' AND COLUMN_DEFAULT IS NULL AND (
          (TABLE_NAME='project_plan_purchase_item' AND COLUMN_NAME='unit_price'
            AND IS_NULLABLE='YES' AND COLUMN_TYPE IN('decimal(18,2)','decimal(24,8)'))
          OR (TABLE_NAME='project_purchase_inbound_item' AND IS_NULLABLE='NO' AND (
            (COLUMN_NAME='unit_price' AND COLUMN_TYPE IN('decimal(18,2)','decimal(24,8)'))
            OR (COLUMN_NAME='amount' AND COLUMN_TYPE IN('decimal(18,2)','decimal(42,12)'))))))<>3 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='采购精度迁移失败：字段属性与预期不符';
    END IF;
    SELECT COLUMN_COMMENT INTO v_plan_comment FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='project_plan_purchase_item' AND COLUMN_NAME='unit_price';
    SELECT COLUMN_COMMENT INTO v_price_comment FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='project_purchase_inbound_item' AND COLUMN_NAME='unit_price';
    SELECT COLUMN_COMMENT INTO v_amount_comment FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='project_purchase_inbound_item' AND COLUMN_NAME='amount';
    IF EXISTS(SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
        AND TABLE_NAME='project_plan_purchase_item' AND COLUMN_NAME='unit_price' AND COLUMN_TYPE='decimal(18,2)') THEN
        SET @precision_sql=CONCAT('ALTER TABLE project_plan_purchase_item MODIFY unit_price DECIMAL(24,8) NULL DEFAULT NULL COMMENT ',QUOTE(v_plan_comment));
        PREPARE precision_stmt FROM @precision_sql;
        SET v_prepared=TRUE;
        EXECUTE precision_stmt;
        DEALLOCATE PREPARE precision_stmt;
        SET v_prepared=FALSE;
    END IF;
    IF EXISTS(SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
        AND TABLE_NAME='project_purchase_inbound_item' AND COLUMN_NAME IN('unit_price','amount') AND COLUMN_TYPE='decimal(18,2)') THEN
        SET @precision_sql=CONCAT('ALTER TABLE project_purchase_inbound_item MODIFY unit_price DECIMAL(24,8) NOT NULL COMMENT ',QUOTE(v_price_comment),
            ', MODIFY amount DECIMAL(42,12) NOT NULL COMMENT ',QUOTE(v_amount_comment));
        PREPARE precision_stmt FROM @precision_sql;
        SET v_prepared=TRUE;
        EXECUTE precision_stmt;
        DEALLOCATE PREPARE precision_stmt;
        SET v_prepared=FALSE;
    END IF;
    IF (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND (
        (TABLE_NAME IN('project_plan_purchase_item','project_purchase_inbound_item') AND COLUMN_NAME='unit_price' AND COLUMN_TYPE='decimal(24,8)')
        OR (TABLE_NAME='project_purchase_inbound_item' AND COLUMN_NAME='amount' AND COLUMN_TYPE='decimal(42,12)')))<>3 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='采购精度迁移失败：目标精度核验失败';
    END IF;
    DO RELEASE_LOCK('ph2_087_purchase_precision');
END$$
DELIMITER ;
CALL ph2_087_purchase_precision();
DROP PROCEDURE ph2_087_purchase_precision;
SELECT '采购精度迁移完成：单价8位、入库计算金额12位，旧业务值未改写' AS result;

-- ===== 33 / 36 project_material_requisition_optional_dept_migration_20261105.sql =====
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

-- ===== 34 / 36 project_repair_labor_owner_20261109.sql =====
-- PH2-092：新增维修工费归属字段。先备份并明确选择数据库；禁止 --force。
-- 只增加可空字段，历史记录不回填；应用对新记录必填校验。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS project_repair_labor_owner_20261109;
DELIMITER $$
CREATE PROCEDURE project_repair_labor_owner_20261109()
BEGIN
  IF DATABASE() IS NULL OR NOT EXISTS (SELECT 1 FROM information_schema.TABLES
      WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'project_repair_labor' AND TABLE_TYPE = 'BASE TABLE') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '维修工费归属迁移失败：未选择数据库或工费表不存在';
  END IF;
  IF EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_repair_labor' AND COLUMN_NAME IN ('owner_dept_id', 'owner_user_id')
      AND (DATA_TYPE <> 'bigint' OR COLUMN_TYPE LIKE '%unsigned%' OR IS_NULLABLE <> 'YES' OR COLUMN_DEFAULT IS NOT NULL OR EXTRA <> '')) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '维修工费归属迁移失败：已有归属字段结构不符合要求';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_repair_labor' AND COLUMN_NAME = 'owner_dept_id') THEN
    ALTER TABLE project_repair_labor ADD COLUMN owner_dept_id BIGINT NULL COMMENT '工费责任部门';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_repair_labor' AND COLUMN_NAME = 'owner_user_id') THEN
    ALTER TABLE project_repair_labor ADD COLUMN owner_user_id BIGINT NULL COMMENT '工费负责人';
  END IF;
END$$
DELIMITER ;
CALL project_repair_labor_owner_20261109();
DROP PROCEDURE project_repair_labor_owner_20261109;

-- ===== 35 / 36 project_flowable_utf8mb4_migration_20261111.sql =====
-- PH2-095 UI-22 已于2026-11-11用户确认停写后由migrate_flowable.py备份并执行，结果见migration-result.json。
-- 仅业务字符串值及动态流程/任务名称列；不改变ID、变量键、排序规则语义、历史业务值。
-- 请先备份指定库，停止业务写入，设置当前库为 ruoyi-vue-pro；禁止使用 --force。
-- DDL隐式提交且可能重建表/等待元数据锁；中断后逐列校验并重跑，不以事务回滚DDL。
SET SESSION lock_wait_timeout = 15;
-- ACT_HI_DETAIL.TEXT_ (现有 varchar(4000) NULL DEFAULT NULL)
SET @ddl = (SELECT IF(CHARACTER_SET_NAME = 'utf8mb4', 'SELECT ''ACT_HI_DETAIL.TEXT_ 已是utf8mb4'' AS result', 'ALTER TABLE `ACT_HI_DETAIL` MODIFY COLUMN `TEXT_` varchar(4000) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NULL DEFAULT NULL') FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='ACT_HI_DETAIL' AND COLUMN_NAME='TEXT_');
-- 缺表/列时@ddl=NULL使PREPARE显性失败，不自动创建或跳过。
PREPARE ph2_095_stmt FROM @ddl;
EXECUTE ph2_095_stmt;
DEALLOCATE PREPARE ph2_095_stmt;
-- ACT_HI_DETAIL.TEXT2_ (现有 varchar(4000) NULL DEFAULT NULL)
SET @ddl = (SELECT IF(CHARACTER_SET_NAME = 'utf8mb4', 'SELECT ''ACT_HI_DETAIL.TEXT2_ 已是utf8mb4'' AS result', 'ALTER TABLE `ACT_HI_DETAIL` MODIFY COLUMN `TEXT2_` varchar(4000) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NULL DEFAULT NULL') FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='ACT_HI_DETAIL' AND COLUMN_NAME='TEXT2_');
-- 缺表/列时@ddl=NULL使PREPARE显性失败，不自动创建或跳过。
PREPARE ph2_095_stmt FROM @ddl;
EXECUTE ph2_095_stmt;
DEALLOCATE PREPARE ph2_095_stmt;
-- ACT_HI_PROCINST.NAME_ (现有 varchar(255) NULL DEFAULT NULL)
SET @ddl = (SELECT IF(CHARACTER_SET_NAME = 'utf8mb4', 'SELECT ''ACT_HI_PROCINST.NAME_ 已是utf8mb4'' AS result', 'ALTER TABLE `ACT_HI_PROCINST` MODIFY COLUMN `NAME_` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NULL DEFAULT NULL') FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='ACT_HI_PROCINST' AND COLUMN_NAME='NAME_');
-- 缺表/列时@ddl=NULL使PREPARE显性失败，不自动创建或跳过。
PREPARE ph2_095_stmt FROM @ddl;
EXECUTE ph2_095_stmt;
DEALLOCATE PREPARE ph2_095_stmt;
-- ACT_HI_TASKINST.NAME_ (现有 varchar(255) NULL DEFAULT NULL)
SET @ddl = (SELECT IF(CHARACTER_SET_NAME = 'utf8mb4', 'SELECT ''ACT_HI_TASKINST.NAME_ 已是utf8mb4'' AS result', 'ALTER TABLE `ACT_HI_TASKINST` MODIFY COLUMN `NAME_` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NULL DEFAULT NULL') FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='ACT_HI_TASKINST' AND COLUMN_NAME='NAME_');
-- 缺表/列时@ddl=NULL使PREPARE显性失败，不自动创建或跳过。
PREPARE ph2_095_stmt FROM @ddl;
EXECUTE ph2_095_stmt;
DEALLOCATE PREPARE ph2_095_stmt;
-- ACT_HI_VARINST.TEXT_ (现有 varchar(4000) NULL DEFAULT NULL)
SET @ddl = (SELECT IF(CHARACTER_SET_NAME = 'utf8mb4', 'SELECT ''ACT_HI_VARINST.TEXT_ 已是utf8mb4'' AS result', 'ALTER TABLE `ACT_HI_VARINST` MODIFY COLUMN `TEXT_` varchar(4000) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NULL DEFAULT NULL') FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='ACT_HI_VARINST' AND COLUMN_NAME='TEXT_');
-- 缺表/列时@ddl=NULL使PREPARE显性失败，不自动创建或跳过。
PREPARE ph2_095_stmt FROM @ddl;
EXECUTE ph2_095_stmt;
DEALLOCATE PREPARE ph2_095_stmt;
-- ACT_HI_VARINST.TEXT2_ (现有 varchar(4000) NULL DEFAULT NULL)
SET @ddl = (SELECT IF(CHARACTER_SET_NAME = 'utf8mb4', 'SELECT ''ACT_HI_VARINST.TEXT2_ 已是utf8mb4'' AS result', 'ALTER TABLE `ACT_HI_VARINST` MODIFY COLUMN `TEXT2_` varchar(4000) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NULL DEFAULT NULL') FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='ACT_HI_VARINST' AND COLUMN_NAME='TEXT2_');
-- 缺表/列时@ddl=NULL使PREPARE显性失败，不自动创建或跳过。
PREPARE ph2_095_stmt FROM @ddl;
EXECUTE ph2_095_stmt;
DEALLOCATE PREPARE ph2_095_stmt;
-- ACT_RU_EXECUTION.NAME_ (现有 varchar(255) NULL DEFAULT NULL)
SET @ddl = (SELECT IF(CHARACTER_SET_NAME = 'utf8mb4', 'SELECT ''ACT_RU_EXECUTION.NAME_ 已是utf8mb4'' AS result', 'ALTER TABLE `ACT_RU_EXECUTION` MODIFY COLUMN `NAME_` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NULL DEFAULT NULL') FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='ACT_RU_EXECUTION' AND COLUMN_NAME='NAME_');
-- 缺表/列时@ddl=NULL使PREPARE显性失败，不自动创建或跳过。
PREPARE ph2_095_stmt FROM @ddl;
EXECUTE ph2_095_stmt;
DEALLOCATE PREPARE ph2_095_stmt;
-- ACT_RU_TASK.NAME_ (现有 varchar(255) NULL DEFAULT NULL)
SET @ddl = (SELECT IF(CHARACTER_SET_NAME = 'utf8mb4', 'SELECT ''ACT_RU_TASK.NAME_ 已是utf8mb4'' AS result', 'ALTER TABLE `ACT_RU_TASK` MODIFY COLUMN `NAME_` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NULL DEFAULT NULL') FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='ACT_RU_TASK' AND COLUMN_NAME='NAME_');
-- 缺表/列时@ddl=NULL使PREPARE显性失败，不自动创建或跳过。
PREPARE ph2_095_stmt FROM @ddl;
EXECUTE ph2_095_stmt;
DEALLOCATE PREPARE ph2_095_stmt;
-- ACT_RU_VARIABLE.TEXT_ (现有 varchar(4000) NULL DEFAULT NULL)
SET @ddl = (SELECT IF(CHARACTER_SET_NAME = 'utf8mb4', 'SELECT ''ACT_RU_VARIABLE.TEXT_ 已是utf8mb4'' AS result', 'ALTER TABLE `ACT_RU_VARIABLE` MODIFY COLUMN `TEXT_` varchar(4000) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NULL DEFAULT NULL') FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='ACT_RU_VARIABLE' AND COLUMN_NAME='TEXT_');
-- 缺表/列时@ddl=NULL使PREPARE显性失败，不自动创建或跳过。
PREPARE ph2_095_stmt FROM @ddl;
EXECUTE ph2_095_stmt;
DEALLOCATE PREPARE ph2_095_stmt;
-- ACT_RU_VARIABLE.TEXT2_ (现有 varchar(4000) NULL DEFAULT NULL)
SET @ddl = (SELECT IF(CHARACTER_SET_NAME = 'utf8mb4', 'SELECT ''ACT_RU_VARIABLE.TEXT2_ 已是utf8mb4'' AS result', 'ALTER TABLE `ACT_RU_VARIABLE` MODIFY COLUMN `TEXT2_` varchar(4000) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NULL DEFAULT NULL') FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='ACT_RU_VARIABLE' AND COLUMN_NAME='TEXT2_');
-- 缺表/列时@ddl=NULL使PREPARE显性失败，不自动创建或跳过。
PREPARE ph2_095_stmt FROM @ddl;
EXECUTE ph2_095_stmt;
DEALLOCATE PREPARE ph2_095_stmt;

-- ===== 36 / 36 production-menu-segment.sql =====
-- 二期线上升级菜单段：仅维护 system_menu；仅在对应应用页面和接口上线后执行。
-- 不授予角色、租户套餐，不创建租户对象，不绑定审批流程。不要加入本地 *_grant_* 脚本。

-- PH2-004/005：客户菜单及操作权限。页面与接口可用后执行，不自动赋予任何角色或租户套餐。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS project_phase2_customer_permission_20260922;
DELIMITER $$
CREATE PROCEDURE project_phase2_customer_permission_20260922()
BEGIN
  DECLARE v_parent BIGINT;
  DECLARE v_customer BIGINT;
  DECLARE v_lock INT DEFAULT 0;
  DECLARE v_release INT;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    ROLLBACK;
    IF v_lock = 1 THEN
      SELECT RELEASE_LOCK('project_phase2_customer_permission_20260922') INTO v_release;
    END IF;
    RESIGNAL;
  END;
  SELECT GET_LOCK('project_phase2_customer_permission_20260922',0) INTO v_lock;
  IF v_lock IS NULL OR v_lock <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '客户权限迁移失败：已有迁移正在执行';
  END IF;
  START TRANSACTION;
  IF (SELECT COUNT(*) FROM system_menu WHERE path='/project' AND type=1 AND deleted=b'0') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '客户权限迁移失败：项目管理目录不存在或不唯一';
  END IF;
  SELECT id INTO v_parent FROM system_menu WHERE path='/project' AND type=1 AND deleted=b'0';
  IF EXISTS (SELECT 1 FROM system_menu WHERE permission IN ('project:customer:query','project:customer:create','project:customer:update')
      GROUP BY permission HAVING COUNT(*) > 1)
    OR EXISTS (SELECT 1 FROM system_menu WHERE permission IN ('project:customer:query','project:customer:create','project:customer:update')
      AND (deleted=b'1' OR status<>0))
    OR EXISTS (SELECT 1 FROM system_menu WHERE parent_id=v_parent AND path='customer' AND deleted=b'0'
      AND permission<>'project:customer:query') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '客户权限迁移失败：已有权限或路由冲突，请先核对';
  END IF;
  INSERT INTO system_menu(name,permission,type,sort,parent_id,path,icon,component,component_name,creator,updater)
    SELECT '客户管理','project:customer:query',2,24,v_parent,'customer','ep:user','project/customer/index','ProjectCustomer','PH2-004','PH2-004'
    WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='project:customer:query');
  SELECT id INTO v_customer FROM system_menu WHERE permission='project:customer:query';
  INSERT INTO system_menu(name,permission,type,sort,parent_id,path,creator,updater)
    SELECT '客户新增','project:customer:create',3,10,v_customer,'','PH2-004','PH2-004'
    WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='project:customer:create');
  INSERT INTO system_menu(name,permission,type,sort,parent_id,path,creator,updater)
    SELECT '客户编辑','project:customer:update',3,20,v_customer,'','PH2-004','PH2-004'
    WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='project:customer:update');
  IF NOT EXISTS (SELECT 1 FROM system_menu WHERE id=v_customer AND type=2 AND parent_id=v_parent
      AND path='customer' AND component='project/customer/index' AND component_name='ProjectCustomer')
    OR EXISTS (SELECT 1 FROM system_menu WHERE permission IN ('project:customer:create','project:customer:update')
      AND (type<>3 OR parent_id<>v_customer)) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '客户权限迁移失败：已有菜单层级或组件不符';
  END IF;
  COMMIT;
  SELECT RELEASE_LOCK('project_phase2_customer_permission_20260922') INTO v_release;
END$$
DELIMITER ;
CALL project_phase2_customer_permission_20260922();
DROP PROCEDURE project_phase2_customer_permission_20260922;
SELECT '客户菜单及三项权限已核对；未修改角色与租户套餐授权' AS result;


-- PH2-049/050：运费菜单及操作权限。页面与接口可用后执行，不自动赋予任何角色或租户套餐。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS project_phase2_freight_permission_20260924;
DELIMITER $$
CREATE PROCEDURE project_phase2_freight_permission_20260924()
BEGIN
  DECLARE v_parent BIGINT;
  DECLARE v_freight BIGINT;
  DECLARE v_lock INT DEFAULT 0;
  DECLARE v_release INT;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    ROLLBACK;
    IF v_lock = 1 THEN
      SELECT RELEASE_LOCK('project_phase2_freight_permission_20260924') INTO v_release;
    END IF;
    RESIGNAL;
  END;
  SELECT GET_LOCK('project_phase2_freight_permission_20260924',0) INTO v_lock;
  IF v_lock IS NULL OR v_lock <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '运费权限迁移失败：已有迁移正在执行';
  END IF;
  START TRANSACTION;
  IF (SELECT COUNT(*) FROM system_menu WHERE path='/project' AND type=1 AND deleted=b'0') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '运费权限迁移失败：项目管理目录不存在或不唯一';
  END IF;
  SELECT id INTO v_parent FROM system_menu WHERE path='/project' AND type=1 AND deleted=b'0';
  IF EXISTS (SELECT 1 FROM system_menu WHERE permission IN ('project:freight:query','project:freight:create')
      GROUP BY permission HAVING COUNT(*) > 1)
    OR EXISTS (SELECT 1 FROM system_menu WHERE permission IN ('project:freight:query','project:freight:create')
      AND (deleted=b'1' OR status<>0))
    OR EXISTS (SELECT 1 FROM system_menu WHERE parent_id=v_parent AND path='freight' AND deleted=b'0'
      AND permission<>'project:freight:query') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '运费权限迁移失败：已有权限或路由冲突，请先核对';
  END IF;
  INSERT INTO system_menu(name,permission,type,sort,parent_id,path,icon,component,component_name,creator,updater)
    SELECT '运费管理','project:freight:query',2,80,v_parent,'freight','ep:van','project/freight/index','ProjectFreight','PH2-049','PH2-049'
    WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='project:freight:query');
  SELECT id INTO v_freight FROM system_menu WHERE permission='project:freight:query';
  INSERT INTO system_menu(name,permission,type,sort,parent_id,path,creator,updater)
    SELECT '运费新增','project:freight:create',3,10,v_freight,'','PH2-049','PH2-049'
    WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='project:freight:create');
  IF NOT EXISTS (SELECT 1 FROM system_menu WHERE id=v_freight AND type=2 AND parent_id=v_parent
      AND path='freight' AND component='project/freight/index' AND component_name='ProjectFreight')
    OR EXISTS (SELECT 1 FROM system_menu WHERE permission IN ('project:freight:create')
      AND (type<>3 OR parent_id<>v_freight)) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '运费权限迁移失败：已有菜单层级或组件不符';
  END IF;
  COMMIT;
  SELECT RELEASE_LOCK('project_phase2_freight_permission_20260924') INTO v_release;
END$$
DELIMITER ;
CALL project_phase2_freight_permission_20260924();
DROP PROCEDURE project_phase2_freight_permission_20260924;
SELECT '运费菜单及两项权限已核对；未修改角色与租户套餐授权' AS result;


-- PH2-046/047：公司成本菜单及操作权限。页面与接口可用后执行，不自动赋予任何角色或租户套餐。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS project_phase2_company_cost_permission_20260924;
DELIMITER $$
CREATE PROCEDURE project_phase2_company_cost_permission_20260924()
BEGIN
  DECLARE v_parent BIGINT;
  DECLARE v_company_cost BIGINT;
  DECLARE v_lock INT DEFAULT 0;
  DECLARE v_release INT;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    ROLLBACK;
    IF v_lock = 1 THEN
      SELECT RELEASE_LOCK('project_phase2_company_cost_permission_20260924') INTO v_release;
    END IF;
    RESIGNAL;
  END;
  SELECT GET_LOCK('project_phase2_company_cost_permission_20260924',0) INTO v_lock;
  IF v_lock IS NULL OR v_lock <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '公司成本权限迁移失败：已有迁移正在执行';
  END IF;
  START TRANSACTION;
  IF (SELECT COUNT(*) FROM system_menu WHERE path='/project' AND type=1 AND deleted=b'0') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '公司成本权限迁移失败：项目管理目录不存在或不唯一';
  END IF;
  SELECT id INTO v_parent FROM system_menu WHERE path='/project' AND type=1 AND deleted=b'0';
  IF EXISTS (SELECT 1 FROM system_menu WHERE permission IN ('project:company-cost:query','project:company-cost:create')
      GROUP BY permission HAVING COUNT(*) > 1)
    OR EXISTS (SELECT 1 FROM system_menu WHERE permission IN ('project:company-cost:query','project:company-cost:create')
      AND (deleted=b'1' OR status<>0))
    OR EXISTS (SELECT 1 FROM system_menu WHERE parent_id=v_parent AND path='company-cost' AND deleted=b'0'
      AND permission<>'project:company-cost:query') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '公司成本权限迁移失败：已有权限或路由冲突，请先核对';
  END IF;
  INSERT INTO system_menu(name,permission,type,sort,parent_id,path,icon,component,component_name,creator,updater)
    SELECT '公司成本管理','project:company-cost:query',2,80,v_parent,'company-cost','ep:coin','project/companyCost/index','ProjectCompanyCost','PH2-046','PH2-046'
    WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='project:company-cost:query');
  SELECT id INTO v_company_cost FROM system_menu WHERE permission='project:company-cost:query';
  INSERT INTO system_menu(name,permission,type,sort,parent_id,path,creator,updater)
    SELECT '公司成本新增','project:company-cost:create',3,10,v_company_cost,'','PH2-046','PH2-046'
    WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='project:company-cost:create');
  IF NOT EXISTS (SELECT 1 FROM system_menu WHERE id=v_company_cost AND type=2 AND parent_id=v_parent
      AND path='company-cost' AND component='project/companyCost/index' AND component_name='ProjectCompanyCost')
    OR EXISTS (SELECT 1 FROM system_menu WHERE permission IN ('project:company-cost:create')
      AND (type<>3 OR parent_id<>v_company_cost)) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '公司成本权限迁移失败：已有菜单层级或组件不符';
  END IF;
  COMMIT;
  SELECT RELEASE_LOCK('project_phase2_company_cost_permission_20260924') INTO v_release;
END$$
DELIMITER ;
CALL project_phase2_company_cost_permission_20260924();
DROP PROCEDURE project_phase2_company_cost_permission_20260924;
SELECT '公司成本菜单及两项权限已核对；未修改角色与租户套餐授权' AS result;


-- PH2-041：财务月度费用菜单与动作。仅建权限定义，不自动赋予角色或租户套餐。
-- PC组件及真实接口可用后执行；财务分组由现有businessMenu负责。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS project_phase2_monthly_expense_permission_20261021;
DELIMITER $$
CREATE PROCEDURE project_phase2_monthly_expense_permission_20261021()
BEGIN
  DECLARE v_parent BIGINT;
  DECLARE v_menu BIGINT;
  DECLARE v_lock INT DEFAULT 0;
  DECLARE v_release INT;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    ROLLBACK;
    IF v_lock = 1 THEN
      SELECT RELEASE_LOCK('project_phase2_monthly_expense_permission_20261021') INTO v_release;
    END IF;
    RESIGNAL;
  END;
  SELECT GET_LOCK('project_phase2_monthly_expense_permission_20261021',0) INTO v_lock;
  IF v_lock IS NULL OR v_lock <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '月度费用权限迁移失败：已有迁移正在执行';
  END IF;
  START TRANSACTION;
  IF (SELECT COUNT(*) FROM system_menu WHERE path='/project' AND type=1 AND deleted=b'0') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '月度费用权限迁移失败：项目目录不存在或不唯一';
  END IF;
  SELECT id INTO v_parent FROM system_menu WHERE path='/project' AND type=1 AND deleted=b'0';
  IF EXISTS (SELECT 1 FROM system_menu WHERE permission IN
      ('project:monthly-expense:query','project:monthly-expense:create','project:monthly-expense:update','project:monthly-expense:confirm')
      GROUP BY permission HAVING COUNT(*) > 1)
    OR EXISTS (SELECT 1 FROM system_menu WHERE permission IN
      ('project:monthly-expense:query','project:monthly-expense:create','project:monthly-expense:update','project:monthly-expense:confirm')
      AND (deleted=b'1' OR status<>0))
    OR EXISTS (SELECT 1 FROM system_menu WHERE parent_id=v_parent AND path='monthly-expense' AND deleted=b'0'
      AND permission<>'project:monthly-expense:query') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '月度费用权限迁移失败：已有权限或路由冲突，请核对';
  END IF;
  INSERT INTO system_menu(name,permission,type,sort,parent_id,path,icon,component,component_name,creator,updater)
    SELECT '月度费用','project:monthly-expense:query',2,79,v_parent,'monthly-expense','ep:calendar',
      'project/monthlyExpense/index','ProjectMonthlyExpense','PH2-041','PH2-041'
    WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='project:monthly-expense:query');
  SELECT id INTO v_menu FROM system_menu WHERE permission='project:monthly-expense:query';
  INSERT INTO system_menu(name,permission,type,sort,parent_id,path,creator,updater)
    SELECT '月度费用录入','project:monthly-expense:create',3,10,v_menu,'','PH2-041','PH2-041'
    WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='project:monthly-expense:create');
  INSERT INTO system_menu(name,permission,type,sort,parent_id,path,creator,updater)
    SELECT '月度费用修改','project:monthly-expense:update',3,20,v_menu,'','PH2-041','PH2-041'
    WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='project:monthly-expense:update');
  INSERT INTO system_menu(name,permission,type,sort,parent_id,path,creator,updater)
    SELECT '月度费用确认','project:monthly-expense:confirm',3,30,v_menu,'','PH2-041','PH2-041'
    WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='project:monthly-expense:confirm');
  IF NOT EXISTS (SELECT 1 FROM system_menu WHERE id=v_menu AND type=2 AND parent_id=v_parent
      AND path='monthly-expense' AND component='project/monthlyExpense/index' AND component_name='ProjectMonthlyExpense')
    OR EXISTS (SELECT 1 FROM system_menu WHERE permission IN
      ('project:monthly-expense:create','project:monthly-expense:update','project:monthly-expense:confirm')
      AND (type<>3 OR parent_id<>v_menu)) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '月度费用权限迁移失败：已有菜单层级或组件不符';
  END IF;
  COMMIT;
  SELECT RELEASE_LOCK('project_phase2_monthly_expense_permission_20261021') INTO v_release;
END$$
DELIMITER ;
CALL project_phase2_monthly_expense_permission_20261021();
DROP PROCEDURE project_phase2_monthly_expense_permission_20261021;
SELECT '月度费用菜单及四项权限已核对；未修改角色与租户套餐授权' AS result;


-- PH2-035仓库档案菜单与操作。仅定义权限，不自动赋予角色或租户套餐。
-- PC组件及真实接口可用后执行；不提供停用、删除或初始化动作。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS project_phase2_warehouse_permission_20261022;
DELIMITER $$
CREATE PROCEDURE project_phase2_warehouse_permission_20261022()
BEGIN
  DECLARE v_parent BIGINT;
  DECLARE v_menu BIGINT;
  DECLARE v_lock INT DEFAULT 0;
  DECLARE v_release INT;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    ROLLBACK;
    IF v_lock = 1 THEN
      SELECT RELEASE_LOCK('project_phase2_warehouse_permission_20261022') INTO v_release;
    END IF;
    RESIGNAL;
  END;
  IF DATABASE() IS NULL THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '仓库权限迁移失败：未选择数据库';
  END IF;
  SELECT GET_LOCK('project_phase2_warehouse_permission_20261022',0) INTO v_lock;
  IF v_lock IS NULL OR v_lock <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '仓库权限迁移失败：已有迁移正在执行';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='system_menu' AND TABLE_TYPE='BASE TABLE' AND ENGINE='InnoDB') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '仓库权限迁移失败：菜单基础表不存在或引擎不符';
  END IF;
  START TRANSACTION;
  IF (SELECT COUNT(*) FROM system_menu WHERE path='/project' AND type=1 AND deleted=b'0') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '仓库权限迁移失败：项目目录不存在或不唯一';
  END IF;
  SELECT id INTO v_parent FROM system_menu WHERE path='/project' AND type=1 AND deleted=b'0';
  IF EXISTS (SELECT 1 FROM system_menu WHERE permission IN
      ('project:warehouse:query','project:warehouse:create','project:warehouse:update')
      GROUP BY permission HAVING COUNT(*) > 1)
    OR EXISTS (SELECT 1 FROM system_menu WHERE permission IN
      ('project:warehouse:query','project:warehouse:create','project:warehouse:update')
      AND (deleted=b'1' OR status<>0))
    OR EXISTS (SELECT 1 FROM system_menu WHERE parent_id=v_parent AND path='warehouse' AND deleted=b'0'
      AND permission<>'project:warehouse:query') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '仓库权限迁移失败：已有权限或路由冲突，请核对';
  END IF;
  INSERT INTO system_menu(name,permission,type,sort,parent_id,path,icon,component,component_name,creator,updater)
    SELECT '仓库管理','project:warehouse:query',2,75,v_parent,'warehouse','ep:house',
      'project/warehouse/index','ProjectWarehouse','PH2-035','PH2-035'
    WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='project:warehouse:query');
  SELECT id INTO v_menu FROM system_menu WHERE permission='project:warehouse:query';
  INSERT INTO system_menu(name,permission,type,sort,parent_id,path,creator,updater)
    SELECT '仓库新增','project:warehouse:create',3,10,v_menu,'','PH2-035','PH2-035'
    WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='project:warehouse:create');
  INSERT INTO system_menu(name,permission,type,sort,parent_id,path,creator,updater)
    SELECT '仓库编辑','project:warehouse:update',3,20,v_menu,'','PH2-035','PH2-035'
    WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='project:warehouse:update');
  IF NOT EXISTS (SELECT 1 FROM system_menu WHERE id=v_menu AND type=2 AND parent_id=v_parent
      AND path='warehouse' AND component='project/warehouse/index' AND component_name='ProjectWarehouse')
    OR EXISTS (SELECT 1 FROM system_menu WHERE permission IN ('project:warehouse:create','project:warehouse:update')
      AND (type<>3 OR parent_id<>v_menu)) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '仓库权限迁移失败：已有菜单层级或组件不符';
  END IF;
  COMMIT;
  SELECT RELEASE_LOCK('project_phase2_warehouse_permission_20261022') INTO v_release;
END$$
DELIMITER ;
CALL project_phase2_warehouse_permission_20261022();
DROP PROCEDURE project_phase2_warehouse_permission_20261022;
SELECT '仓库菜单及三项权限已核对；未修改角色与租户套餐授权' AS result;


-- PH2-035：只定义独立初始化按钮，不自动授予角色或套餐。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS ph2_035_stock_initialization_permission_20261026;
DELIMITER $$
CREATE PROCEDURE ph2_035_stock_initialization_permission_20261026()
BEGIN
    DECLARE v_lock INT DEFAULT 0;
    DECLARE v_parent BIGINT DEFAULT NULL;
    DECLARE v_project BIGINT DEFAULT NULL;
    DECLARE v_added INT DEFAULT 0;
    DECLARE v_message TEXT;
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        GET DIAGNOSTICS CONDITION 1 v_message=MESSAGE_TEXT;
        ROLLBACK;
        IF v_lock=1 THEN DO RELEASE_LOCK('ph2_035_stock_initialization_permission_20261026'); END IF;
        IF v_message LIKE '库存初始化权限迁移失败：%' THEN RESIGNAL;
        ELSE
            SET v_message=LEFT(CONCAT('库存初始化权限迁移失败：数据库执行异常：',v_message),128);
            RESIGNAL SET MESSAGE_TEXT=v_message;
        END IF;
    END;
    IF DATABASE() IS NULL THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存初始化权限迁移失败：未选择数据库'; END IF;
    SELECT GET_LOCK('ph2_035_stock_initialization_permission_20261026',0) INTO v_lock;
    IF v_lock IS NULL OR v_lock<>1 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存初始化权限迁移失败：已有迁移正在执行'; END IF;
    IF NOT EXISTS(SELECT 1 FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE()
        AND TABLE_NAME='system_menu' AND TABLE_TYPE='BASE TABLE' AND ENGINE='InnoDB') THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存初始化权限迁移失败：菜单基础表不存在或引擎不符';
    END IF;
    START TRANSACTION;
    IF (SELECT COUNT(*) FROM system_menu WHERE path='/project' AND type=1 AND deleted=0)<>1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存初始化权限迁移失败：项目目录缺失或不唯一';
    END IF;
    SELECT id INTO v_project FROM system_menu WHERE path='/project' AND type=1
        AND parent_id=0 AND status=0 AND deleted=0 FOR UPDATE;
    IF v_project IS NULL THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存初始化权限迁移失败：项目目录未启用或层级不符'; END IF;
    IF (SELECT COUNT(*) FROM system_menu WHERE permission='project:warehouse:query')<>1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存初始化权限迁移失败：仓库查询菜单缺失或不唯一';
    END IF;
    SELECT id INTO v_parent FROM system_menu WHERE permission='project:warehouse:query'
        AND type=2 AND parent_id=v_project AND path='warehouse' AND component='project/warehouse/index'
        AND component_name='ProjectWarehouse' AND status=0 AND deleted=0 FOR UPDATE;
    IF v_parent IS NULL THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存初始化权限迁移失败：仓库查询菜单结构或状态不符'; END IF;
    IF (SELECT COUNT(*) FROM system_menu WHERE permission='project:stock-initialization:create')>1
        OR EXISTS(SELECT 1 FROM system_menu WHERE permission='project:stock-initialization:create'
        AND (BINARY permission<>BINARY 'project:stock-initialization:create'
             OR name<>'库存初始化' OR type<>3 OR parent_id<>v_parent OR status<>0 OR deleted<>0
             OR path IS NULL OR path<>'' OR component IS NOT NULL OR component_name IS NOT NULL)) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存初始化权限迁移失败：已有初始化权限不兼容';
    END IF;
    INSERT INTO system_menu(name,permission,type,sort,parent_id,path,creator,updater)
    SELECT '库存初始化','project:stock-initialization:create',3,30,v_parent,'','PH2-035-init','PH2-035-init'
        WHERE NOT EXISTS(SELECT 1 FROM system_menu WHERE permission='project:stock-initialization:create');
    SET v_added=ROW_COUNT();
    COMMIT;
    DO RELEASE_LOCK('ph2_035_stock_initialization_permission_20261026');
    SELECT v_added AS added_menu_permissions;
END$$
DELIMITER ;
CALL ph2_035_stock_initialization_permission_20261026();
DROP PROCEDURE ph2_035_stock_initialization_permission_20261026;
SELECT '库存初始化权限定义完成：未修改角色或套餐授权' AS result;


-- PH2-075/076：维修工费和采购页面定义。只修改 system_menu，不授予角色或租户套餐。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS ph2_production_repair_purchase_menus_20261112;
DELIMITER $$
CREATE PROCEDURE ph2_production_repair_purchase_menus_20261112()
BEGIN
  DECLARE v_lock INT DEFAULT 0;
  DECLARE v_project_page BIGINT DEFAULT NULL;
  DECLARE v_repair_parent BIGINT DEFAULT NULL;
  DECLARE v_repair BIGINT DEFAULT NULL;
  DECLARE v_plan BIGINT DEFAULT NULL;
  DECLARE v_plan_parent BIGINT DEFAULT NULL;
  DECLARE v_plan_permission VARCHAR(100);
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    ROLLBACK;
    IF v_lock=1 THEN DO RELEASE_LOCK('ph2_production_repair_purchase_menus_20261112'); END IF;
    RESIGNAL;
  END;
  SELECT GET_LOCK('ph2_production_repair_purchase_menus_20261112',0) INTO v_lock;
  IF v_lock IS NULL OR v_lock<>1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='维修工费／采购菜单迁移失败：已有迁移正在执行';
  END IF;
  START TRANSACTION;
  IF (SELECT COUNT(*) FROM system_menu WHERE permission='project:base:query' AND type=2 AND status=0 AND deleted=0)<>1
    OR (SELECT COUNT(*) FROM system_menu WHERE component='project/planApproval/index' AND type=2 AND status=0 AND deleted=0)<>1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='维修工费／采购菜单迁移失败：项目档案或计划入口缺失、不唯一';
  END IF;
  SELECT id,parent_id INTO v_project_page,v_repair_parent FROM system_menu
    WHERE permission='project:base:query' AND type=2 AND status=0 AND deleted=0 FOR UPDATE;
  SELECT id,parent_id,permission INTO v_plan,v_plan_parent,v_plan_permission FROM system_menu
    WHERE component='project/planApproval/index' AND type=2 AND status=0 AND deleted=0 FOR UPDATE;

  IF (SELECT COUNT(*) FROM system_menu WHERE permission='project:repair-labor:create')>1
    OR EXISTS(SELECT 1 FROM system_menu WHERE permission='project:repair-labor:create'
      AND (status<>0 OR deleted<>0 OR NOT (
        (type=3 AND parent_id=v_project_page AND (path<=>'') AND COALESCE(component,'')='')
        OR (type=2 AND parent_id=v_repair_parent AND (BINARY path<=>BINARY 'repair-labor')
          AND (BINARY component<=>BINARY 'project/repairLabor/index')
          AND (BINARY component_name<=>BINARY 'ProjectRepairLaborPage')))))
    OR EXISTS(SELECT 1 FROM system_menu WHERE
      ((parent_id=v_repair_parent AND path='repair-labor') OR component='project/repairLabor/index'
        OR component_name='ProjectRepairLaborPage') AND permission<>'project:repair-labor:create') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='维修工费菜单迁移失败：已有权限、路由或组件冲突';
  END IF;
  SELECT id INTO v_repair FROM system_menu WHERE permission='project:repair-labor:create' FOR UPDATE;
  IF v_repair IS NULL THEN
    INSERT INTO system_menu(name,permission,type,sort,parent_id,path,icon,component,component_name,creator,updater)
    VALUES('维修工费','project:repair-labor:create',2,95,v_repair_parent,'repair-labor','ep:money',
      'project/repairLabor/index','ProjectRepairLaborPage','PH2-075','PH2-075');
  ELSE
    -- 保留原权限记录的 ID，原有授权关系继续指向同一个菜单。
    UPDATE system_menu SET name='维修工费',type=2,parent_id=v_repair_parent,path='repair-labor',
      component='project/repairLabor/index',component_name='ProjectRepairLaborPage',
      icon='ep:money',visible=b'1',sort=95,updater='PH2-075'
    WHERE id=v_repair AND type=3;
  END IF;

  IF (SELECT COUNT(*) FROM system_menu WHERE component='project/purchaseApproval/index')>1
    OR EXISTS(SELECT 1 FROM system_menu WHERE component='project/purchaseApproval/index'
      AND (type<>2 OR parent_id<>v_plan_parent OR NOT(BINARY path<=>BINARY 'purchase-approval')
        OR NOT(BINARY component<=>BINARY 'project/purchaseApproval/index')
        OR NOT(BINARY component_name<=>BINARY 'ProjectPurchaseApproval')
        OR BINARY permission<>BINARY v_plan_permission OR deleted<>0))
    OR EXISTS(SELECT 1 FROM system_menu WHERE
      ((parent_id=v_plan_parent AND path='purchase-approval') OR component_name='ProjectPurchaseApproval')
      AND NOT(component<=>'project/purchaseApproval/index')) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='采购菜单迁移失败：已有路由或组件冲突';
  END IF;
  INSERT INTO system_menu(name,permission,type,sort,parent_id,path,icon,component,component_name,
    status,visible,keep_alive,always_show,creator,updater)
  SELECT '采购审批',permission,2,sort+1,parent_id,'purchase-approval','ep:shopping-cart',
    'project/purchaseApproval/index','ProjectPurchaseApproval',status,visible,keep_alive,always_show,'PH2-076','PH2-076'
  FROM system_menu WHERE id=v_plan
    AND NOT EXISTS(SELECT 1 FROM system_menu WHERE component='project/purchaseApproval/index');
  COMMIT;
  DO RELEASE_LOCK('ph2_production_repair_purchase_menus_20261112');
END$$
DELIMITER ;
CALL ph2_production_repair_purchase_menus_20261112();
DROP PROCEDURE ph2_production_repair_purchase_menus_20261112;


-- PH2-034：仅定义成本调整六个全局菜单权限，不创建租户对象或授予权限。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS ph2_production_stock_cost_menu_20261112;
DELIMITER $$
CREATE PROCEDURE ph2_production_stock_cost_menu_20261112()
BEGIN
  DECLARE v_lock INT DEFAULT 0;
  DECLARE v_project BIGINT DEFAULT NULL;
  DECLARE v_page BIGINT DEFAULT NULL;
  DECLARE v_index INT DEFAULT 0;
  DECLARE v_parent BIGINT;
  DECLARE v_type INT;
  DECLARE v_permission VARCHAR(100);
  DECLARE v_name VARCHAR(50);
  DECLARE v_path VARCHAR(200);
  DECLARE v_component VARCHAR(255);
  DECLARE v_component_name VARCHAR(255);
  DECLARE v_added INT DEFAULT 0;
  DECLARE v_message TEXT;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    GET DIAGNOSTICS CONDITION 1 v_message=MESSAGE_TEXT;
    ROLLBACK;
    IF v_lock=1 THEN DO RELEASE_LOCK('ph2_production_stock_cost_menu_20261112'); END IF;
    SET v_message=LEFT(CONCAT('成本调整配置失败：',v_message),128);
    RESIGNAL SET MESSAGE_TEXT=v_message;
  END;
  IF DATABASE() IS NULL THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='未选择数据库'; END IF;
  SELECT GET_LOCK('ph2_production_stock_cost_menu_20261112',0) INTO v_lock;
  IF v_lock IS NULL OR v_lock<>1 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='同名迁移正在执行'; END IF;
  IF (SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='system_menu' AND TABLE_TYPE='BASE TABLE' AND ENGINE='InnoDB')<>1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='配置基础表缺失或非事务引擎';
  END IF;
  START TRANSACTION;
  IF (SELECT COUNT(*) FROM system_menu WHERE path='/project')<>1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='项目根目录缺失、重复或软删除冲突';
  END IF;
  SELECT id INTO v_project FROM system_menu WHERE BINARY path=BINARY '/project' AND type=1
    AND parent_id=0 AND status=0 AND deleted=0 AND permission=''
    AND (component IS NULL OR component='') AND (component_name IS NULL OR component_name='') FOR UPDATE;
  IF v_project IS NULL THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='项目父节点必须为启用的纯导航目录'; END IF;
  IF EXISTS(SELECT 1 FROM system_menu WHERE
      (path='stock-cost-adjustment' AND parent_id=v_project OR component='project/stockCostAdjustment/index'
       OR component_name='ProjectStockCostAdjustment') AND permission<>'project:stock-cost-adjustment:query') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='成本调整路由或组件被其它菜单占用';
  END IF;
  WHILE v_index<6 DO
    SET v_permission=CONCAT('project:stock-cost-adjustment:',ELT(v_index+1,'query','create','update','submit','check','finance'));
    SET v_name=ELT(v_index+1,'成本调整','成本调整新增','成本调整编辑','成本调整提交','成本调整仓库核对','成本调整财务审核');
    SET v_type=IF(v_index=0,2,3);
    SET v_parent=IF(v_index=0,v_project,v_page);
    SET v_path=IF(v_index=0,'stock-cost-adjustment','');
    SET v_component=IF(v_index=0,'project/stockCostAdjustment/index',NULL);
    SET v_component_name=IF(v_index=0,'ProjectStockCostAdjustment',NULL);
    IF (SELECT COUNT(*) FROM system_menu WHERE permission=v_permission)>1 OR EXISTS(
      SELECT 1 FROM system_menu WHERE permission=v_permission AND
      (BINARY permission<>BINARY v_permission OR BINARY name<>BINARY v_name OR type<>v_type OR parent_id<>v_parent
       OR NOT(BINARY path<=>BINARY v_path) OR NOT(BINARY component<=>BINARY v_component)
       OR NOT(BINARY component_name<=>BINARY v_component_name) OR status<>0 OR deleted<>0 OR visible<>1)) THEN
      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='同名权限重复、软删除或菜单定义不兼容';
    END IF;
    INSERT INTO system_menu(name,permission,type,sort,parent_id,path,icon,component,component_name,creator,updater)
      SELECT v_name,v_permission,v_type,IF(v_index=0,76,v_index*10),v_parent,v_path,
             IF(v_index=0,'ep:money','#'),v_component,v_component_name,'PH2-034-config','PH2-034-config'
      WHERE NOT EXISTS(SELECT 1 FROM system_menu WHERE permission=v_permission);
    SET v_added=v_added+ROW_COUNT();
    IF v_index=0 THEN SELECT id INTO v_page FROM system_menu WHERE permission=v_permission FOR UPDATE; END IF;
    SET v_index=v_index+1;
  END WHILE;
  COMMIT;
  DO RELEASE_LOCK('ph2_production_stock_cost_menu_20261112');
  SELECT v_added AS added_menu_permissions;
END$$
DELIMITER ;
CALL ph2_production_stock_cost_menu_20261112();
DROP PROCEDURE ph2_production_stock_cost_menu_20261112;
SELECT '成本调整菜单完成：未创建对象、授权或部署流程' AS result;

-- 旧余额仍保留；统计待核对的存量，不补造批次或估价。
SELECT tenant_id, COUNT(*) AS positive_legacy_balance_rows
FROM project_stock_balance WHERE deleted=b'0' AND current_qty>0
GROUP BY tenant_id ORDER BY tenant_id;
SELECT RELEASE_LOCK('zxjx_ph2_prod_upgrade_20261112') AS released;
SELECT '二期数据库升级完成；线上角色授权及审批配置按实际分工确认' AS result;
