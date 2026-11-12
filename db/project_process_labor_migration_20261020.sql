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
