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
