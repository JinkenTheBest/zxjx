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
