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

