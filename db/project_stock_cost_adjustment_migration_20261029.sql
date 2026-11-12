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
