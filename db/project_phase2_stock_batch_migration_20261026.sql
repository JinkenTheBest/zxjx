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

