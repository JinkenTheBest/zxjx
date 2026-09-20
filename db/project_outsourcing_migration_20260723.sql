-- Project outsourcing schema upgrade (2026-07-23).
-- Intended for mysql CLI import; DELIMITER is handled by the mysql client.
-- Release contract: database migration is forward-only.
-- Application rollback is allowed only to a version that supports the post-migration schema and multi-row output-cost split semantics.
-- No down migration is provided because split cost facts cannot be losslessly collapsed to the legacy unique-key shape.

SET NAMES utf8mb4;
SET @project_outsourcing_migration_error = NULL;

DROP PROCEDURE IF EXISTS `project_outsourcing_migration_20260723`;
DELIMITER $$

CREATE PROCEDURE `project_outsourcing_migration_20260723`()
BEGIN
  DECLARE v_lock_acquired INT DEFAULT 0;
  DECLARE v_lock_release INT DEFAULT 0;
  DECLARE v_column_count BIGINT DEFAULT 0;
  DECLARE v_conflict_count BIGINT DEFAULT 0;
  DECLARE v_stock_conflict_count BIGINT DEFAULT 0;
  DECLARE v_cost_conflict_count BIGINT DEFAULT 0;
  DECLARE v_cost_idempotency_conflict_count BIGINT DEFAULT 0;
  DECLARE v_index_count BIGINT DEFAULT 0;
  DECLARE v_index_columns VARCHAR(255) DEFAULT NULL;
  DECLARE v_index_non_unique INT DEFAULT NULL;
  DECLARE v_index_sub_part BIGINT DEFAULT 0;
  DECLARE v_schema_column_hash CHAR(64) DEFAULT NULL;
  DECLARE v_schema_index_hash CHAR(64) DEFAULT NULL;
  DECLARE v_existing_table_name VARCHAR(128) DEFAULT NULL;
  DECLARE v_message VARCHAR(128);
  DECLARE v_error_message TEXT DEFAULT NULL;

  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    GET DIAGNOSTICS CONDITION 1 v_error_message = MESSAGE_TEXT;
    SET @project_outsourcing_migration_error = LEFT(v_error_message, 64);
    IF v_lock_acquired = 1 THEN
      SELECT RELEASE_LOCK('project_outsourcing_migration_20260723') INTO v_lock_release;
    END IF;
  END;

  SELECT GET_LOCK('project_outsourcing_migration_20260723', 0) INTO v_lock_acquired;
  IF COALESCE(v_lock_acquired, 0) <> 1 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'outsourcing_migration_lock_unavailable';
  END IF;

  SELECT COUNT(*) INTO v_column_count
  FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND ((`TABLE_NAME` = 'project_stock_ledger'
          AND `COLUMN_NAME` IN ('tenant_id', 'reverse_source_id'))
      OR (`TABLE_NAME` = 'project_cost_ledger'
          AND `COLUMN_NAME` IN ('tenant_id', 'remark')));
  IF v_column_count <> 4 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'outsourcing_base_schema_missing';
  END IF;

  SELECT COUNT(*) INTO v_column_count
  FROM `information_schema`.`TABLES`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_cost_ledger' AND `ENGINE` = 'InnoDB'
    AND `TABLE_COLLATION` = 'utf8mb4_unicode_ci' AND `TABLE_TYPE` = 'BASE TABLE';
  IF v_column_count <> 1 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'outsourcing_cost_ledger_table_shape_invalid';
  END IF;

  SELECT COUNT(*) INTO v_column_count
  FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_stock_ledger' AND `COLUMN_NAME` = 'reverse_source_id'
    AND `COLUMN_TYPE` = 'bigint' AND `IS_NULLABLE` = 'YES' AND `COLUMN_DEFAULT` IS NULL
    AND `COLLATION_NAME` IS NULL AND `EXTRA` = '';
  IF v_column_count <> 1 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'outsourcing_stock_reverse_source_column_shape_invalid';
  END IF;

  SET v_existing_table_name = NULL;
  SELECT `TABLE_NAME` INTO v_existing_table_name
  FROM `information_schema`.`TABLES`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` IN (
      'project_outsourcing_vendor', 'project_outsourcing_order', 'project_outsourcing_order_item',
      'project_outsourcing_issue', 'project_outsourcing_issue_item', 'project_outsourcing_receipt',
      'project_outsourcing_receipt_item', 'project_outsourcing_receipt_consumption_mapping',
      'project_outsourcing_virtual_outflow_allocation', 'project_outsourcing_output_cost_allocation',
      'project_outsourcing_reconciliation', 'project_outsourcing_reconciliation_charge',
      'project_outsourcing_reconciliation_loss', 'project_outsourcing_reconciliation_cancel_snapshot',
      'project_outsourcing_command_dedup')
    AND (`ENGINE` <> 'InnoDB' OR `TABLE_COLLATION` <> 'utf8mb4_unicode_ci'
      OR `TABLE_TYPE` <> 'BASE TABLE')
  ORDER BY `TABLE_NAME` LIMIT 1;
  IF v_existing_table_name IS NOT NULL THEN
    SET v_message = CONCAT('outsourcing_partial_schema_shape_conflict tables ', v_existing_table_name);
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = v_message;
  END IF;

  SET SESSION group_concat_max_len = 1048576;
  SET v_existing_table_name = NULL;
  SELECT actual.`TABLE_NAME` INTO v_existing_table_name
  FROM (
    SELECT `TABLE_NAME`, SHA2(GROUP_CONCAT(CONCAT_WS('|', `TABLE_NAME`, `ORDINAL_POSITION`, `COLUMN_NAME`,
             `COLUMN_TYPE`, `IS_NULLABLE`, COALESCE(`COLUMN_DEFAULT`, '<NULL>'), `EXTRA`,
             COALESCE(`COLLATION_NAME`, '')) ORDER BY `ORDINAL_POSITION` SEPARATOR '#~#'), 256) AS column_hash
    FROM `information_schema`.`COLUMNS`
    WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` LIKE 'project_outsourcing_%'
    GROUP BY `TABLE_NAME`
  ) actual
  WHERE actual.`TABLE_NAME` IN (
      'project_outsourcing_vendor', 'project_outsourcing_order', 'project_outsourcing_order_item',
      'project_outsourcing_issue', 'project_outsourcing_issue_item', 'project_outsourcing_receipt',
      'project_outsourcing_receipt_item', 'project_outsourcing_receipt_consumption_mapping',
      'project_outsourcing_virtual_outflow_allocation', 'project_outsourcing_output_cost_allocation',
      'project_outsourcing_reconciliation', 'project_outsourcing_reconciliation_charge',
      'project_outsourcing_reconciliation_loss', 'project_outsourcing_reconciliation_cancel_snapshot',
      'project_outsourcing_command_dedup')
    AND actual.column_hash <> CASE actual.`TABLE_NAME`
      WHEN 'project_outsourcing_command_dedup' THEN '3b59167aeca2afae15bc2da600c47169e5f757105f352ca50c50175cba5852e6'
      WHEN 'project_outsourcing_issue' THEN 'e5f353750b1c349134ff2e83bccdb7e9d9b3ac003d8865ea72fae84ef864e6ef'
      WHEN 'project_outsourcing_issue_item' THEN '676b038d1d01d7b40a751cd0fd19c5e2b558b45a4ca058294effde1cce101522'
      WHEN 'project_outsourcing_order' THEN 'f5ab7d5462b1f41cbf49235bd83db431b8da869626696911a1b23519a887e20b'
      WHEN 'project_outsourcing_order_item' THEN 'f07711f0a4c5981efd64f53edb4b78cc5680d166442599750271ac6be33a8449'
      WHEN 'project_outsourcing_output_cost_allocation' THEN '64589b3b0248d25c81100d212e4181cdc7f6ec97db6432bda32f3aa5604d6247'
      WHEN 'project_outsourcing_receipt' THEN '3b80345e5d8f329c8fdab25f8ffabefc09303ea5bccb45713751aa03a73d1007'
      WHEN 'project_outsourcing_receipt_consumption_mapping' THEN '5b4cfbc3a144f55cec9ac0bfb022c6fae24005ce3748620a5fee603805d916aa'
      WHEN 'project_outsourcing_receipt_item' THEN 'a65c8bb1cce781887bac0ede5a306e72d60184467b4b693fa822cabd03c529f7'
      WHEN 'project_outsourcing_reconciliation' THEN '9f03fa42e36109ad76b0a243619a3b5bd42a6d9d57eb4571cf499df06cd234a3'
      WHEN 'project_outsourcing_reconciliation_cancel_snapshot' THEN '509a630cf1701494a90359c6f87b9abeb1551d95d43b0e4628170e3b044a5ae0'
      WHEN 'project_outsourcing_reconciliation_charge' THEN 'daaffe23c60ea5f904fc2ce5c9cd55fd5f88af541e127fb6428d7db5957a3ad4'
      WHEN 'project_outsourcing_reconciliation_loss' THEN '413542566e4c97b596505504c93d4200d11cfa359d970036331baac1fe9c4959'
      WHEN 'project_outsourcing_vendor' THEN '55bbb25eda85bd137337231d12a658df899278ab687e8d7ce4b4394677c1116e'
      WHEN 'project_outsourcing_virtual_outflow_allocation' THEN '35bd295aa9874bd6fddba2a3d5cf9000b0f0e1c665a3b97b43d8307d8c2aa9a6'
    END
  ORDER BY actual.`TABLE_NAME` LIMIT 1;
  IF v_existing_table_name IS NOT NULL THEN
    SET v_message = CONCAT('outsourcing_partial_schema_shape_conflict columns ', v_existing_table_name);
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = v_message;
  END IF;

  SET v_existing_table_name = NULL;
  SELECT actual.`TABLE_NAME` INTO v_existing_table_name
  FROM (
    SELECT `TABLE_NAME`, SHA2(GROUP_CONCAT(CONCAT_WS('|', `TABLE_NAME`, `INDEX_NAME`, `NON_UNIQUE`,
             `SEQ_IN_INDEX`, `COLUMN_NAME`, COALESCE(`SUB_PART`, '<NULL>'), `INDEX_TYPE`)
             ORDER BY `INDEX_NAME`, `SEQ_IN_INDEX` SEPARATOR '#~#'), 256) AS index_hash
    FROM `information_schema`.`STATISTICS`
    WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` LIKE 'project_outsourcing_%'
    GROUP BY `TABLE_NAME`
  ) actual
  WHERE actual.`TABLE_NAME` IN (
      'project_outsourcing_vendor', 'project_outsourcing_order', 'project_outsourcing_order_item',
      'project_outsourcing_issue', 'project_outsourcing_issue_item', 'project_outsourcing_receipt',
      'project_outsourcing_receipt_item', 'project_outsourcing_receipt_consumption_mapping',
      'project_outsourcing_virtual_outflow_allocation', 'project_outsourcing_output_cost_allocation',
      'project_outsourcing_reconciliation', 'project_outsourcing_reconciliation_charge',
      'project_outsourcing_reconciliation_loss', 'project_outsourcing_reconciliation_cancel_snapshot',
      'project_outsourcing_command_dedup')
    AND NOT (actual.index_hash <=> CASE actual.`TABLE_NAME`
      WHEN 'project_outsourcing_command_dedup' THEN '8b2bd9b1a11d06e9c90184075e5bd12eefdd7ead3cc1e561610a651636ac8b0d'
      WHEN 'project_outsourcing_issue' THEN '61314a62afab295eef3fd8383db35896c19e8f424d0321441597471a6a8b41f9'
      WHEN 'project_outsourcing_issue_item' THEN '14d41bb72cbcfc89d9c1d51017f620370f6692dd6264b3b2d541705f1add51c3'
      WHEN 'project_outsourcing_order' THEN '93a7048bb30f2a471c98ae3287bbff6443e65ccc737ff47740ba95ee48043c06'
      WHEN 'project_outsourcing_order_item' THEN 'd27a6509887510d32a5e870efee86c0b733a1fdbea17041f16cc2171b5aea28b'
      WHEN 'project_outsourcing_output_cost_allocation' THEN 'd8e7e2f9bcb7a679a2b869333ad7181f6c99bf4e35a038c6c4dfdbfade9f8450'
      WHEN 'project_outsourcing_receipt' THEN 'd680014156b76a51b982028ff9d0f44cd559f4db1facf727e413533f172f989a'
      WHEN 'project_outsourcing_receipt_consumption_mapping' THEN 'bbb45eaa7120078dce037141d3bae14de8bfb4b954b01b7aaaabb3a2c1e06159'
      WHEN 'project_outsourcing_receipt_item' THEN 'adc4ee8afe5e6ee90de6fd9cced97aad95b19fb4ac0621c56fc11895f50f5299'
      WHEN 'project_outsourcing_reconciliation' THEN 'f4bcd4be46fe2980f2f9f0b011367518e9af3b00b0adb3da5aaa848d9682b353'
      WHEN 'project_outsourcing_reconciliation_cancel_snapshot' THEN 'ff59d1d94260dcbac8c2505ddbc7cfa58ab8fb9e66a6ce9265892910cbdee64a'
      WHEN 'project_outsourcing_reconciliation_charge' THEN '1138d2ed5963a501a625093d423a317d7603606c1f8cf8c2a16115059f8095b3'
      WHEN 'project_outsourcing_reconciliation_loss' THEN '8f3315ef409dd70146c1cf9be97c26d4d5f42fc62b049b1cc3b5984834954726'
      WHEN 'project_outsourcing_vendor' THEN '3e9096b7141ce190eb5520f48d69eb02eb7a5f8ee3717c8b7606c21be517dfe5'
      WHEN 'project_outsourcing_virtual_outflow_allocation' THEN 'f0c2538155efb8caa0f585f5239978f2f08ae8461b9dcc855f42dcc54bd05609'
    END)
    AND NOT (actual.`TABLE_NAME` = 'project_outsourcing_output_cost_allocation'
      AND actual.index_hash = '1dbf26940025ae23bf0df1cf3ab46e0303dfd1a72f3037f4e8e7bc7f96e2c765')
  ORDER BY actual.`TABLE_NAME` LIMIT 1;
  IF v_existing_table_name IS NOT NULL THEN
    SET v_message = CONCAT('outsourcing_partial_schema_shape_conflict indexes ', v_existing_table_name);
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = v_message;
  END IF;

  SELECT COUNT(*) INTO v_conflict_count
  FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_cost_ledger'
    AND `COLUMN_NAME` IN ('idempotency_key', 'reverse_flag', 'reverse_source_id')
    AND NOT ((`COLUMN_NAME` = 'idempotency_key' AND `COLUMN_TYPE` = 'varchar(100)'
              AND `IS_NULLABLE` = 'YES' AND `COLUMN_DEFAULT` IS NULL
              AND `COLLATION_NAME` = 'utf8mb4_unicode_ci' AND `EXTRA` = '')
      OR (`COLUMN_NAME` = 'reverse_flag' AND `COLUMN_TYPE` = 'tinyint(1)'
              AND `IS_NULLABLE` = 'NO' AND `COLUMN_DEFAULT` = '0'
              AND `COLLATION_NAME` IS NULL AND `EXTRA` = '')
      OR (`COLUMN_NAME` = 'reverse_source_id' AND `COLUMN_TYPE` = 'bigint'
              AND `IS_NULLABLE` = 'YES' AND `COLUMN_DEFAULT` IS NULL
              AND `COLLATION_NAME` IS NULL AND `EXTRA` = ''));
  IF v_conflict_count > 0 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'outsourcing_cost_ledger_column_shape_invalid';
  END IF;

  SELECT COUNT(*), GROUP_CONCAT(`COLUMN_NAME` ORDER BY `SEQ_IN_INDEX` SEPARATOR ','),
         MIN(`NON_UNIQUE`), MAX(COALESCE(`SUB_PART`, 0))
    INTO v_index_count, v_index_columns, v_index_non_unique, v_index_sub_part
  FROM `information_schema`.`STATISTICS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_stock_ledger'
    AND `INDEX_NAME` = 'uk_stock_ledger_reverse_source';
  IF v_index_count > 0 AND (v_index_count <> 2 OR v_index_columns <> 'tenant_id,reverse_source_id'
      OR v_index_non_unique <> 0 OR v_index_sub_part <> 0) THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'outsourcing_index_shape_invalid stock_reverse';
  END IF;

  SELECT COUNT(*), GROUP_CONCAT(`COLUMN_NAME` ORDER BY `SEQ_IN_INDEX` SEPARATOR ','),
         MIN(`NON_UNIQUE`), MAX(COALESCE(`SUB_PART`, 0))
    INTO v_index_count, v_index_columns, v_index_non_unique, v_index_sub_part
  FROM `information_schema`.`STATISTICS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_cost_ledger'
    AND `INDEX_NAME` = 'uk_cost_ledger_idempotency';
  IF v_index_count > 0 AND (v_index_count <> 2 OR v_index_columns <> 'tenant_id,idempotency_key'
      OR v_index_non_unique <> 0 OR v_index_sub_part <> 0) THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'outsourcing_index_shape_invalid cost_idempotency';
  END IF;

  SELECT COUNT(*), GROUP_CONCAT(`COLUMN_NAME` ORDER BY `SEQ_IN_INDEX` SEPARATOR ','),
         MIN(`NON_UNIQUE`), MAX(COALESCE(`SUB_PART`, 0))
    INTO v_index_count, v_index_columns, v_index_non_unique, v_index_sub_part
  FROM `information_schema`.`STATISTICS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_cost_ledger'
    AND `INDEX_NAME` = 'uk_cost_ledger_reverse_source';
  IF v_index_count > 0 AND (v_index_count <> 2 OR v_index_columns <> 'tenant_id,reverse_source_id'
      OR v_index_non_unique <> 0 OR v_index_sub_part <> 0) THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'outsourcing_index_shape_invalid cost_reverse';
  END IF;

  SELECT COUNT(*) INTO v_column_count
  FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_cost_ledger'
    AND `COLUMN_NAME` = 'idempotency_key';
  IF v_column_count = 1 THEN
    SELECT COUNT(*) INTO v_cost_idempotency_conflict_count
    FROM (
      SELECT 1
      FROM `project_cost_ledger`
      WHERE `idempotency_key` IS NOT NULL
      GROUP BY `tenant_id`, `idempotency_key`
      HAVING COUNT(*) > 1
    ) AS cost_idempotency_conflicts;
  END IF;
  IF v_cost_idempotency_conflict_count > 0 THEN
    SET v_message = CONCAT('outsourcing_cost_idempotency_conflict count=',
                           v_cost_idempotency_conflict_count);
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = v_message;
  END IF;

  SELECT COUNT(*) INTO v_stock_conflict_count
  FROM (
    SELECT 1
    FROM `project_stock_ledger`
    WHERE `reverse_source_id` IS NOT NULL
    GROUP BY `tenant_id`, `reverse_source_id`
    HAVING COUNT(*) > 1
  ) AS stock_conflicts;

  SELECT COUNT(*) INTO v_column_count
  FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_cost_ledger'
    AND `COLUMN_NAME` = 'reverse_source_id';
  IF v_column_count = 1 THEN
    SELECT COUNT(*) INTO v_cost_conflict_count
    FROM (
      SELECT 1
      FROM `project_cost_ledger`
      WHERE `reverse_source_id` IS NOT NULL
      GROUP BY `tenant_id`, `reverse_source_id`
      HAVING COUNT(*) > 1
    ) AS cost_conflicts;
  END IF;

  SET v_conflict_count = v_stock_conflict_count + v_cost_conflict_count;
  IF v_conflict_count > 0 THEN
    SET v_message = CONCAT('outsourcing_reverse_source_conflict count=', v_conflict_count);
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = v_message;
  END IF;

  SELECT COUNT(*) INTO v_column_count
  FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_cost_ledger'
    AND `COLUMN_NAME` = 'idempotency_key';
  IF v_column_count = 0 THEN
    ALTER TABLE `project_cost_ledger`
      ADD COLUMN `idempotency_key` VARCHAR(100) NULL COMMENT '幂等键' AFTER `remark`;
  END IF;

  SELECT COUNT(*) INTO v_column_count
  FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_cost_ledger'
    AND `COLUMN_NAME` = 'reverse_flag';
  IF v_column_count = 0 THEN
    ALTER TABLE `project_cost_ledger`
      ADD COLUMN `reverse_flag` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否反向流水' AFTER `idempotency_key`;
  END IF;

  SELECT COUNT(*) INTO v_column_count
  FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_cost_ledger'
    AND `COLUMN_NAME` = 'reverse_source_id';
  IF v_column_count = 0 THEN
    ALTER TABLE `project_cost_ledger`
      ADD COLUMN `reverse_source_id` BIGINT NULL COMMENT '反向来源流水 ID' AFTER `reverse_flag`;
  END IF;

  SELECT COUNT(*) INTO v_column_count
  FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_cost_ledger'
    AND ((`COLUMN_NAME` = 'idempotency_key' AND `COLUMN_TYPE` = 'varchar(100)' AND `IS_NULLABLE` = 'YES'
          AND `COLUMN_DEFAULT` IS NULL AND `COLLATION_NAME` = 'utf8mb4_unicode_ci' AND `EXTRA` = '')
      OR (`COLUMN_NAME` = 'reverse_flag' AND `COLUMN_TYPE` = 'tinyint(1)' AND `IS_NULLABLE` = 'NO'
          AND `COLUMN_DEFAULT` = '0' AND `COLLATION_NAME` IS NULL AND `EXTRA` = '')
      OR (`COLUMN_NAME` = 'reverse_source_id' AND `COLUMN_TYPE` = 'bigint' AND `IS_NULLABLE` = 'YES'
          AND `COLUMN_DEFAULT` IS NULL AND `COLLATION_NAME` IS NULL AND `EXTRA` = ''));
  IF v_column_count <> 3 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'outsourcing_cost_ledger_column_shape_invalid';
  END IF;

  SELECT COUNT(*), GROUP_CONCAT(`COLUMN_NAME` ORDER BY `SEQ_IN_INDEX` SEPARATOR ','),
         MIN(`NON_UNIQUE`), MAX(COALESCE(`SUB_PART`, 0))
    INTO v_index_count, v_index_columns, v_index_non_unique, v_index_sub_part
  FROM `information_schema`.`STATISTICS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_stock_ledger'
    AND `INDEX_NAME` = 'uk_stock_ledger_reverse_source';
  IF v_index_count = 0 THEN
    ALTER TABLE `project_stock_ledger`
      ADD UNIQUE KEY `uk_stock_ledger_reverse_source` (`tenant_id`, `reverse_source_id`);
  ELSEIF v_index_count <> 2 OR v_index_columns <> 'tenant_id,reverse_source_id'
      OR v_index_non_unique <> 0 OR v_index_sub_part <> 0 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'outsourcing_index_shape_invalid stock_reverse';
  END IF;

  SELECT COUNT(*), GROUP_CONCAT(`COLUMN_NAME` ORDER BY `SEQ_IN_INDEX` SEPARATOR ','),
         MIN(`NON_UNIQUE`), MAX(COALESCE(`SUB_PART`, 0))
    INTO v_index_count, v_index_columns, v_index_non_unique, v_index_sub_part
  FROM `information_schema`.`STATISTICS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_cost_ledger'
    AND `INDEX_NAME` = 'uk_cost_ledger_idempotency';
  IF v_index_count = 0 THEN
    ALTER TABLE `project_cost_ledger`
      ADD UNIQUE KEY `uk_cost_ledger_idempotency` (`tenant_id`, `idempotency_key`);
  ELSEIF v_index_count <> 2 OR v_index_columns <> 'tenant_id,idempotency_key'
      OR v_index_non_unique <> 0 OR v_index_sub_part <> 0 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'outsourcing_index_shape_invalid cost_idempotency';
  END IF;

  SELECT COUNT(*), GROUP_CONCAT(`COLUMN_NAME` ORDER BY `SEQ_IN_INDEX` SEPARATOR ','),
         MIN(`NON_UNIQUE`), MAX(COALESCE(`SUB_PART`, 0))
    INTO v_index_count, v_index_columns, v_index_non_unique, v_index_sub_part
  FROM `information_schema`.`STATISTICS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_cost_ledger'
    AND `INDEX_NAME` = 'uk_cost_ledger_reverse_source';
  IF v_index_count = 0 THEN
    ALTER TABLE `project_cost_ledger`
      ADD UNIQUE KEY `uk_cost_ledger_reverse_source` (`tenant_id`, `reverse_source_id`);
  ELSEIF v_index_count <> 2 OR v_index_columns <> 'tenant_id,reverse_source_id'
      OR v_index_non_unique <> 0 OR v_index_sub_part <> 0 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'outsourcing_index_shape_invalid cost_reverse';
  END IF;

  CREATE TABLE IF NOT EXISTS `project_outsourcing_vendor` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT 'ID', `vendor_code` VARCHAR(64) NOT NULL COMMENT '供应商编码',
    `vendor_name` VARCHAR(200) NOT NULL COMMENT '供应商名称', `status` VARCHAR(32) NOT NULL COMMENT '状态',
    `contact_name` VARCHAR(100) NULL COMMENT '联系人', `contact_phone` VARCHAR(64) NULL COMMENT '联系电话',
    `tax_number` VARCHAR(64) NULL COMMENT '纳税人识别号', `default_tax_rate` DECIMAL(8,4) NOT NULL COMMENT '默认税率',
    `remark` VARCHAR(500) NULL COMMENT '备注', `creator` VARCHAR(64) NULL COMMENT '创建者',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间', `updater` VARCHAR(64) NULL COMMENT '更新者',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` BIT(1) NOT NULL DEFAULT b'0' COMMENT '是否删除', `tenant_id` BIGINT NOT NULL DEFAULT 0 COMMENT '租户编号',
    PRIMARY KEY (`id`), UNIQUE KEY `uk_outsourcing_vendor_code` (`vendor_code`, `tenant_id`),
    KEY `idx_outsourcing_vendor_status` (`status`, `tenant_id`)
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='外协供应商';

  CREATE TABLE IF NOT EXISTS `project_outsourcing_order` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT 'ID', `order_no` VARCHAR(64) NOT NULL COMMENT '外协单号',
    `project_id` BIGINT NOT NULL COMMENT '项目 ID', `plan_approval_id` BIGINT NOT NULL COMMENT '计划审批 ID',
    `vendor_id` BIGINT NOT NULL COMMENT '供应商 ID', `vendor_code_snapshot` VARCHAR(64) NOT NULL COMMENT '供应商编码快照',
    `vendor_name_snapshot` VARCHAR(200) NOT NULL COMMENT '供应商名称快照', `order_type` VARCHAR(32) NOT NULL COMMENT '外协类型',
    `currency` VARCHAR(8) NOT NULL DEFAULT 'CNY' COMMENT '币种', `planned_start_date` DATE NULL COMMENT '计划开始日期',
    `planned_end_date` DATE NULL COMMENT '计划结束日期', `status` VARCHAR(32) NOT NULL COMMENT '状态',
    `released_by` BIGINT NULL COMMENT '发布人', `released_at` DATETIME NULL COMMENT '发布时间',
    `reconciliation_time` DATETIME NULL COMMENT '对账完成时间', `cancel_reason` VARCHAR(500) NULL COMMENT '取消原因',
    `remark` VARCHAR(500) NULL COMMENT '备注', `creator` VARCHAR(64) NULL COMMENT '创建者',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间', `updater` VARCHAR(64) NULL COMMENT '更新者',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` BIT(1) NOT NULL DEFAULT b'0' COMMENT '是否删除', `tenant_id` BIGINT NOT NULL DEFAULT 0 COMMENT '租户编号',
    PRIMARY KEY (`id`), UNIQUE KEY `uk_outsourcing_order_no` (`order_no`, `tenant_id`),
    KEY `idx_outsourcing_order_project` (`project_id`, `tenant_id`), KEY `idx_outsourcing_order_plan` (`plan_approval_id`, `tenant_id`),
    KEY `idx_outsourcing_order_vendor` (`vendor_id`, `tenant_id`), KEY `idx_outsourcing_order_status` (`status`, `tenant_id`)
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='外协订单';

  CREATE TABLE IF NOT EXISTS `project_outsourcing_order_item` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT 'ID', `order_id` BIGINT NOT NULL COMMENT '外协订单 ID',
    `item_role` VARCHAR(32) NOT NULL COMMENT '明细角色', `return_of_item_id` BIGINT NULL COMMENT '返修对应投入明细 ID',
    `material_id` BIGINT NOT NULL COMMENT '物料 ID', `material_code_snapshot` VARCHAR(64) NOT NULL COMMENT '物料编码快照',
    `material_name_snapshot` VARCHAR(200) NOT NULL COMMENT '物料名称快照', `spec_model_snapshot` VARCHAR(200) NULL COMMENT '规格型号快照',
    `unit_snapshot` VARCHAR(32) NOT NULL COMMENT '计量单位快照', `planned_quantity` DECIMAL(18,4) NOT NULL COMMENT '计划数量',
    `cancelled_quantity` DECIMAL(18,4) NOT NULL DEFAULT 0 COMMENT '取消数量', `settlement_basis` VARCHAR(32) NOT NULL COMMENT '结算依据',
    `settlement_quantity` DECIMAL(18,4) NOT NULL COMMENT '结算数量', `tax_included_unit_price` DECIMAL(18,2) NOT NULL COMMENT '含税单价',
    `tax_rate` DECIMAL(8,4) NOT NULL COMMENT '税率', `remark` VARCHAR(500) NULL COMMENT '备注',
    `creator` VARCHAR(64) NULL COMMENT '创建者', `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updater` VARCHAR(64) NULL COMMENT '更新者', `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` BIT(1) NOT NULL DEFAULT b'0' COMMENT '是否删除', `tenant_id` BIGINT NOT NULL DEFAULT 0 COMMENT '租户编号',
    PRIMARY KEY (`id`), KEY `idx_outsourcing_order_item_order` (`order_id`, `tenant_id`),
    KEY `idx_outsourcing_order_item_material` (`material_id`, `tenant_id`), KEY `idx_outsourcing_order_item_return` (`return_of_item_id`, `tenant_id`)
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='外协订单明细';

  CREATE TABLE IF NOT EXISTS `project_outsourcing_issue` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT 'ID', `issue_no` VARCHAR(64) NOT NULL COMMENT '发料单号',
    `order_id` BIGINT NOT NULL COMMENT '外协订单 ID', `project_id` BIGINT NOT NULL COMMENT '项目 ID',
    `status` VARCHAR(32) NOT NULL COMMENT '状态', `request_id` VARCHAR(100) NULL COMMENT '确认请求 ID',
    `confirmed_by` BIGINT NULL COMMENT '确认人', `confirmed_at` DATETIME NULL COMMENT '确认时间',
    `reverse_request_id` VARCHAR(100) NULL COMMENT '反冲请求 ID', `reversed_by` BIGINT NULL COMMENT '反冲人',
    `reversed_at` DATETIME NULL COMMENT '反冲时间', `reverse_reason` VARCHAR(500) NULL COMMENT '反冲原因',
    `remark` VARCHAR(500) NULL COMMENT '备注', `creator` VARCHAR(64) NULL COMMENT '创建者',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间', `updater` VARCHAR(64) NULL COMMENT '更新者',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` BIT(1) NOT NULL DEFAULT b'0' COMMENT '是否删除', `tenant_id` BIGINT NOT NULL DEFAULT 0 COMMENT '租户编号',
    PRIMARY KEY (`id`), UNIQUE KEY `uk_outsourcing_issue_no` (`issue_no`, `tenant_id`),
    KEY `idx_outsourcing_issue_order` (`order_id`, `tenant_id`), KEY `idx_outsourcing_issue_project` (`project_id`, `tenant_id`),
    KEY `idx_outsourcing_issue_status` (`status`, `tenant_id`)
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='外协发料单';

  CREATE TABLE IF NOT EXISTS `project_outsourcing_issue_item` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT 'ID', `issue_id` BIGINT NOT NULL COMMENT '发料单 ID',
    `order_item_id` BIGINT NOT NULL COMMENT '投入订单明细 ID', `material_id` BIGINT NOT NULL COMMENT '物料 ID',
    `material_code_snapshot` VARCHAR(64) NOT NULL COMMENT '物料编码快照', `material_name_snapshot` VARCHAR(200) NOT NULL COMMENT '物料名称快照',
    `spec_model_snapshot` VARCHAR(200) NULL COMMENT '规格型号快照', `unit_snapshot` VARCHAR(32) NOT NULL COMMENT '计量单位快照',
    `quantity` DECIMAL(18,4) NOT NULL COMMENT '发料数量', `inventory_unit_cost` DECIMAL(18,2) NULL COMMENT '库存单位成本快照',
    `source_warehouse_code` VARCHAR(64) NOT NULL COMMENT '来源仓库编码', `source_warehouse_name` VARCHAR(200) NULL COMMENT '来源仓库名称',
    `target_warehouse_code` VARCHAR(64) NULL COMMENT '历史目标虚拟仓编码；单仓发料不再使用', `target_warehouse_name` VARCHAR(200) NULL COMMENT '目标虚拟仓名称',
    `source_stock_ledger_id` BIGINT NULL COMMENT '来源库存流水 ID', `target_stock_ledger_id` BIGINT NULL COMMENT '目标库存流水 ID',
    `creator` VARCHAR(64) NULL COMMENT '创建者', `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updater` VARCHAR(64) NULL COMMENT '更新者', `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` BIT(1) NOT NULL DEFAULT b'0' COMMENT '是否删除', `tenant_id` BIGINT NOT NULL DEFAULT 0 COMMENT '租户编号',
    PRIMARY KEY (`id`), KEY `idx_outsourcing_issue_item_issue` (`issue_id`, `tenant_id`),
    KEY `idx_outsourcing_issue_item_order_item` (`order_item_id`, `tenant_id`), KEY `idx_outsourcing_issue_item_material` (`material_id`, `tenant_id`)
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='外协发料明细';

  CREATE TABLE IF NOT EXISTS `project_outsourcing_receipt` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT 'ID', `receipt_no` VARCHAR(64) NOT NULL COMMENT '收货单号',
    `order_id` BIGINT NOT NULL COMMENT '外协订单 ID', `project_id` BIGINT NOT NULL COMMENT '项目 ID',
    `status` VARCHAR(32) NOT NULL COMMENT '状态', `request_id` VARCHAR(100) NULL COMMENT '确认请求 ID',
    `confirmed_by` BIGINT NULL COMMENT '确认人', `confirmed_at` DATETIME NULL COMMENT '确认时间',
    `reverse_request_id` VARCHAR(100) NULL COMMENT '反冲请求 ID', `reversed_by` BIGINT NULL COMMENT '反冲人',
    `reversed_at` DATETIME NULL COMMENT '反冲时间', `reverse_reason` VARCHAR(500) NULL COMMENT '反冲原因',
    `remark` VARCHAR(500) NULL COMMENT '备注', `creator` VARCHAR(64) NULL COMMENT '创建者',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间', `updater` VARCHAR(64) NULL COMMENT '更新者',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` BIT(1) NOT NULL DEFAULT b'0' COMMENT '是否删除', `tenant_id` BIGINT NOT NULL DEFAULT 0 COMMENT '租户编号',
    PRIMARY KEY (`id`), UNIQUE KEY `uk_outsourcing_receipt_no` (`receipt_no`, `tenant_id`),
    KEY `idx_outsourcing_receipt_order` (`order_id`, `tenant_id`), KEY `idx_outsourcing_receipt_project` (`project_id`, `tenant_id`),
    KEY `idx_outsourcing_receipt_status` (`status`, `tenant_id`)
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='外协收货单';

  CREATE TABLE IF NOT EXISTS `project_outsourcing_receipt_item` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT 'ID', `receipt_id` BIGINT NOT NULL COMMENT '收货单 ID',
    `order_item_id` BIGINT NOT NULL COMMENT '订单明细 ID', `item_type` VARCHAR(32) NOT NULL COMMENT '收货明细类型',
    `material_id` BIGINT NOT NULL COMMENT '物料 ID', `material_code_snapshot` VARCHAR(64) NOT NULL COMMENT '物料编码快照',
    `material_name_snapshot` VARCHAR(200) NOT NULL COMMENT '物料名称快照', `spec_model_snapshot` VARCHAR(200) NULL COMMENT '规格型号快照',
    `unit_snapshot` VARCHAR(32) NOT NULL COMMENT '计量单位快照', `quantity` DECIMAL(18,4) NOT NULL COMMENT '数量',
    `source_warehouse_code` VARCHAR(64) NULL COMMENT '来源仓库编码', `source_warehouse_name` VARCHAR(200) NULL COMMENT '来源仓库名称',
    `target_warehouse_code` VARCHAR(64) NULL COMMENT '目标仓库编码', `target_warehouse_name` VARCHAR(200) NULL COMMENT '目标仓库名称',
    `source_stock_ledger_id` BIGINT NULL COMMENT '来源库存流水 ID', `target_stock_ledger_id` BIGINT NULL COMMENT '目标库存流水 ID',
    `creator` VARCHAR(64) NULL COMMENT '创建者', `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updater` VARCHAR(64) NULL COMMENT '更新者', `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` BIT(1) NOT NULL DEFAULT b'0' COMMENT '是否删除', `tenant_id` BIGINT NOT NULL DEFAULT 0 COMMENT '租户编号',
    PRIMARY KEY (`id`), KEY `idx_outsourcing_receipt_item_receipt` (`receipt_id`, `tenant_id`),
    KEY `idx_outsourcing_receipt_item_order_item` (`order_item_id`, `tenant_id`), KEY `idx_outsourcing_receipt_item_material` (`material_id`, `tenant_id`)
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='外协收货明细';

  CREATE TABLE IF NOT EXISTS `project_outsourcing_receipt_consumption_mapping` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT 'ID', `receipt_id` BIGINT NOT NULL COMMENT '收货单 ID',
    `output_receipt_item_id` BIGINT NOT NULL COMMENT '产出收货明细 ID', `sort_no` INT NOT NULL COMMENT '排序号',
    `source_issue_item_id` BIGINT NOT NULL COMMENT '来源发料明细 ID', `quantity` DECIMAL(18,4) NOT NULL COMMENT '耗用数量',
    `creator` VARCHAR(64) NULL COMMENT '创建者', `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updater` VARCHAR(64) NULL COMMENT '更新者', `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` BIT(1) NOT NULL DEFAULT b'0' COMMENT '是否删除', `tenant_id` BIGINT NOT NULL DEFAULT 0 COMMENT '租户编号',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_outsourcing_receipt_consumption_item_sort` (`output_receipt_item_id`, `sort_no`, `tenant_id`),
    UNIQUE KEY `uk_outsourcing_receipt_consumption_item_source` (`output_receipt_item_id`, `source_issue_item_id`, `tenant_id`),
    KEY `idx_outsourcing_receipt_consumption_receipt` (`receipt_id`, `tenant_id`),
    KEY `idx_outsourcing_receipt_consumption_source` (`source_issue_item_id`, `tenant_id`)
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='外协收货草稿耗料映射';

  CREATE TABLE IF NOT EXISTS `project_outsourcing_virtual_outflow_allocation` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT 'ID', `outflow_type` VARCHAR(32) NOT NULL COMMENT '出流类型',
    `outflow_id` BIGINT NOT NULL COMMENT '出流单据 ID', `outflow_item_id` BIGINT NOT NULL COMMENT '出流明细 ID',
    `source_issue_item_id` BIGINT NOT NULL COMMENT '来源发料明细 ID', `source_stock_ledger_id` BIGINT NOT NULL COMMENT '来源库存流水 ID',
    `quantity` DECIMAL(18,4) NOT NULL COMMENT '分配数量', `unit_cost` DECIMAL(18,2) NOT NULL COMMENT '单位成本',
    `amount` DECIMAL(18,2) NOT NULL COMMENT '分配金额', `creator` VARCHAR(64) NULL COMMENT '创建者',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间', `updater` VARCHAR(64) NULL COMMENT '更新者',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` BIT(1) NOT NULL DEFAULT b'0' COMMENT '是否删除', `tenant_id` BIGINT NOT NULL DEFAULT 0 COMMENT '租户编号',
    PRIMARY KEY (`id`), UNIQUE KEY `uk_outsourcing_virtual_allocation` (`outflow_type`, `outflow_item_id`, `source_issue_item_id`, `tenant_id`),
    KEY `idx_outsourcing_virtual_allocation_outflow` (`outflow_type`, `outflow_id`, `tenant_id`),
    KEY `idx_outsourcing_virtual_allocation_source` (`source_issue_item_id`, `tenant_id`)
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='外协虚拟仓出流分配';

  CREATE TABLE IF NOT EXISTS `project_outsourcing_output_cost_allocation` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT 'ID', `output_receipt_item_id` BIGINT NOT NULL COMMENT '产出收货明细 ID',
    `consumption_allocation_id` BIGINT NOT NULL COMMENT '投入消耗分配 ID', `allocated_input_quantity` DECIMAL(18,4) NOT NULL COMMENT '分配投入数量',
    `allocated_input_cost` DECIMAL(18,2) NOT NULL COMMENT '分配投入成本', `output_quantity` DECIMAL(18,4) NOT NULL COMMENT '产出数量',
    `service_gross_amount` DECIMAL(18,2) NOT NULL COMMENT '服务含税金额', `service_net_amount` DECIMAL(18,2) NOT NULL COMMENT '服务未税金额',
    `service_tax_amount` DECIMAL(18,2) NOT NULL COMMENT '服务税额', `output_unit_cost` DECIMAL(18,2) NOT NULL COMMENT '产出单位成本',
    `rounding_remainder` DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '舍入尾差', `creator` VARCHAR(64) NULL COMMENT '创建者',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间', `updater` VARCHAR(64) NULL COMMENT '更新者',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` BIT(1) NOT NULL DEFAULT b'0' COMMENT '是否删除', `tenant_id` BIGINT NOT NULL DEFAULT 0 COMMENT '租户编号',
    PRIMARY KEY (`id`), UNIQUE KEY `uk_outsourcing_output_consumption` (`consumption_allocation_id`, `output_receipt_item_id`, `tenant_id`),
    KEY `idx_outsourcing_output_cost_item` (`output_receipt_item_id`, `tenant_id`)
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='外协产出成本分配';

  SELECT COUNT(*), GROUP_CONCAT(`COLUMN_NAME` ORDER BY `SEQ_IN_INDEX` SEPARATOR ','),
         MIN(`NON_UNIQUE`), MAX(COALESCE(`SUB_PART`, 0))
    INTO v_index_count, v_index_columns, v_index_non_unique, v_index_sub_part
  FROM `information_schema`.`STATISTICS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` = 'project_outsourcing_output_cost_allocation'
    AND `INDEX_NAME` = 'uk_outsourcing_output_consumption';
  IF v_index_count = 2 AND v_index_columns = 'consumption_allocation_id,tenant_id'
      AND v_index_non_unique = 0 AND v_index_sub_part = 0 THEN
    ALTER TABLE `project_outsourcing_output_cost_allocation`
      DROP INDEX `uk_outsourcing_output_consumption`,
      ADD UNIQUE KEY `uk_outsourcing_output_consumption`
        (`consumption_allocation_id`, `output_receipt_item_id`, `tenant_id`);
  ELSEIF v_index_count <> 3
      OR v_index_columns <> 'consumption_allocation_id,output_receipt_item_id,tenant_id'
      OR v_index_non_unique <> 0 OR v_index_sub_part <> 0 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'outsourcing_index_shape_invalid output_consumption';
  END IF;

  CREATE TABLE IF NOT EXISTS `project_outsourcing_reconciliation` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT 'ID', `reconciliation_no` VARCHAR(64) NOT NULL COMMENT '对账单号',
    `order_id` BIGINT NOT NULL COMMENT '外协订单 ID', `project_id` BIGINT NOT NULL COMMENT '项目 ID',
    `status` VARCHAR(32) NOT NULL COMMENT '状态', `active_slot` TINYINT NULL COMMENT '活动对账槽位',
    `service_gross_amount` DECIMAL(18,2) NOT NULL COMMENT '服务含税金额', `service_net_amount` DECIMAL(18,2) NOT NULL COMMENT '服务未税金额',
    `service_tax_amount` DECIMAL(18,2) NOT NULL COMMENT '服务税额', `company_loss_cost` DECIMAL(18,2) NOT NULL COMMENT '公司承担损耗成本',
    `vendor_loss_deduction` DECIMAL(18,2) NOT NULL COMMENT '供应商损耗扣款', `adjustment_amount` DECIMAL(18,2) NOT NULL COMMENT '调整金额',
    `payable_amount` DECIMAL(18,2) NOT NULL COMMENT '应付金额', `request_id` VARCHAR(100) NULL COMMENT '确认请求 ID',
    `confirmed_by` BIGINT NULL COMMENT '确认人', `confirmed_at` DATETIME NULL COMMENT '确认时间',
    `reverse_request_id` VARCHAR(100) NULL COMMENT '反冲请求 ID', `reversed_by` BIGINT NULL COMMENT '反冲人',
    `reversed_at` DATETIME NULL COMMENT '反冲时间', `reverse_reason` VARCHAR(500) NULL COMMENT '反冲原因',
    `remark` VARCHAR(500) NULL COMMENT '备注', `creator` VARCHAR(64) NULL COMMENT '创建者',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间', `updater` VARCHAR(64) NULL COMMENT '更新者',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` BIT(1) NOT NULL DEFAULT b'0' COMMENT '是否删除', `tenant_id` BIGINT NOT NULL DEFAULT 0 COMMENT '租户编号',
    PRIMARY KEY (`id`), UNIQUE KEY `uk_outsourcing_reconciliation_no` (`reconciliation_no`, `tenant_id`),
    UNIQUE KEY `uk_outsourcing_reconciliation_active` (`tenant_id`, `order_id`, `active_slot`),
    KEY `idx_outsourcing_reconciliation_project` (`project_id`, `tenant_id`), KEY `idx_outsourcing_reconciliation_status` (`status`, `tenant_id`)
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='外协对账单';

  CREATE TABLE IF NOT EXISTS `project_outsourcing_reconciliation_charge` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT 'ID', `reconciliation_id` BIGINT NOT NULL COMMENT '对账单 ID',
    `charge_type` VARCHAR(32) NOT NULL COMMENT '费用类型', `order_item_id` BIGINT NULL COMMENT '订单明细 ID',
    `loss_id` BIGINT NULL COMMENT '损耗明细 ID', `settlement_basis` VARCHAR(32) NULL COMMENT '结算依据',
    `quantity` DECIMAL(18,4) NULL COMMENT '结算数量', `tax_included_unit_price` DECIMAL(18,2) NULL COMMENT '含税单价',
    `tax_rate` DECIMAL(8,4) NULL COMMENT '税率', `gross_amount` DECIMAL(18,2) NOT NULL COMMENT '含税金额',
    `net_amount` DECIMAL(18,2) NOT NULL COMMENT '未税金额', `tax_amount` DECIMAL(18,2) NOT NULL COMMENT '税额',
    `remark` VARCHAR(500) NULL COMMENT '备注', `creator` VARCHAR(64) NULL COMMENT '创建者',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间', `updater` VARCHAR(64) NULL COMMENT '更新者',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` BIT(1) NOT NULL DEFAULT b'0' COMMENT '是否删除', `tenant_id` BIGINT NOT NULL DEFAULT 0 COMMENT '租户编号',
    PRIMARY KEY (`id`), KEY `idx_outsourcing_reconciliation_charge_parent` (`reconciliation_id`, `tenant_id`),
    KEY `idx_outsourcing_reconciliation_charge_item` (`order_item_id`, `tenant_id`), KEY `idx_outsourcing_reconciliation_charge_loss` (`loss_id`, `tenant_id`)
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='外协对账费用';

  CREATE TABLE IF NOT EXISTS `project_outsourcing_reconciliation_loss` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT 'ID', `reconciliation_id` BIGINT NOT NULL COMMENT '对账单 ID',
    `order_item_id` BIGINT NOT NULL COMMENT '投入订单明细 ID', `quantity` DECIMAL(18,4) NOT NULL COMMENT '损耗数量',
    `responsibility` VARCHAR(32) NOT NULL COMMENT '责任方', `reason` VARCHAR(500) NOT NULL COMMENT '损耗原因',
    `unit_cost` DECIMAL(18,2) NOT NULL COMMENT '单位成本快照', `amount` DECIMAL(18,2) NOT NULL COMMENT '损耗金额',
    `creator` VARCHAR(64) NULL COMMENT '创建者', `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updater` VARCHAR(64) NULL COMMENT '更新者', `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` BIT(1) NOT NULL DEFAULT b'0' COMMENT '是否删除', `tenant_id` BIGINT NOT NULL DEFAULT 0 COMMENT '租户编号',
    PRIMARY KEY (`id`), KEY `idx_outsourcing_reconciliation_loss_parent` (`reconciliation_id`, `tenant_id`),
    KEY `idx_outsourcing_reconciliation_loss_item` (`order_item_id`, `tenant_id`)
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='外协对账损耗';

  CREATE TABLE IF NOT EXISTS `project_outsourcing_reconciliation_cancel_snapshot` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT 'ID', `reconciliation_id` BIGINT NOT NULL COMMENT '对账单 ID',
    `order_item_id` BIGINT NOT NULL COMMENT '订单明细 ID', `cancelled_quantity_before` DECIMAL(18,4) NOT NULL COMMENT '取消前数量',
    `cancelled_quantity_delta` DECIMAL(18,4) NOT NULL COMMENT '本次取消数量', `creator` VARCHAR(64) NULL COMMENT '创建者',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间', `updater` VARCHAR(64) NULL COMMENT '更新者',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` BIT(1) NOT NULL DEFAULT b'0' COMMENT '是否删除', `tenant_id` BIGINT NOT NULL DEFAULT 0 COMMENT '租户编号',
    PRIMARY KEY (`id`), UNIQUE KEY `uk_outsourcing_reconciliation_cancel_item` (`reconciliation_id`, `order_item_id`, `tenant_id`),
    KEY `idx_outsourcing_reconciliation_cancel_item` (`order_item_id`, `tenant_id`)
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='外协对账取消数量快照';

  CREATE TABLE IF NOT EXISTS `project_outsourcing_command_dedup` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT 'ID', `request_id` VARCHAR(100) NOT NULL COMMENT '请求 ID',
    `action` VARCHAR(64) NOT NULL COMMENT '动作', `business_type` VARCHAR(64) NOT NULL COMMENT '业务类型',
    `business_id` BIGINT NULL COMMENT '业务 ID', `request_hash` VARCHAR(64) NOT NULL COMMENT '请求摘要',
    `status` VARCHAR(32) NOT NULL COMMENT '处理状态', `result_id` BIGINT NULL COMMENT '结果 ID',
    `result_json` JSON NULL COMMENT '结果快照', `creator` VARCHAR(64) NULL COMMENT '创建者',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间', `updater` VARCHAR(64) NULL COMMENT '更新者',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` BIT(1) NOT NULL DEFAULT b'0' COMMENT '是否删除', `tenant_id` BIGINT NOT NULL DEFAULT 0 COMMENT '租户编号',
    PRIMARY KEY (`id`), UNIQUE KEY `uk_outsourcing_command` (`tenant_id`, `request_id`, `action`),
    KEY `idx_outsourcing_command_business` (`business_type`, `business_id`, `tenant_id`), KEY `idx_outsourcing_command_status` (`status`, `tenant_id`)
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='外协命令幂等记录';

  SELECT COUNT(*) INTO v_column_count
  FROM `information_schema`.`TABLES`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `ENGINE` = 'InnoDB'
    AND `TABLE_COLLATION` = 'utf8mb4_unicode_ci'
    AND `TABLE_TYPE` = 'BASE TABLE'
    AND `TABLE_NAME` IN (
      'project_outsourcing_vendor', 'project_outsourcing_order', 'project_outsourcing_order_item',
      'project_outsourcing_issue', 'project_outsourcing_issue_item', 'project_outsourcing_receipt',
      'project_outsourcing_receipt_item', 'project_outsourcing_receipt_consumption_mapping',
      'project_outsourcing_virtual_outflow_allocation',
      'project_outsourcing_output_cost_allocation', 'project_outsourcing_reconciliation',
      'project_outsourcing_reconciliation_charge', 'project_outsourcing_reconciliation_loss',
      'project_outsourcing_reconciliation_cancel_snapshot', 'project_outsourcing_command_dedup');
  IF v_column_count <> 15 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'outsourcing_schema_shape_conflict tables';
  END IF;

  SET SESSION group_concat_max_len = 1048576;
  SELECT SHA2(GROUP_CONCAT(CONCAT_WS('|', `TABLE_NAME`, `ORDINAL_POSITION`, `COLUMN_NAME`,
             `COLUMN_TYPE`, `IS_NULLABLE`, COALESCE(`COLUMN_DEFAULT`, '<NULL>'), `EXTRA`,
             COALESCE(`COLLATION_NAME`, ''))
             ORDER BY `TABLE_NAME`, `ORDINAL_POSITION` SEPARATOR '#~#'), 256)
    INTO v_schema_column_hash
  FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` IN (
      'project_outsourcing_vendor', 'project_outsourcing_order', 'project_outsourcing_order_item',
      'project_outsourcing_issue', 'project_outsourcing_issue_item', 'project_outsourcing_receipt',
      'project_outsourcing_receipt_item', 'project_outsourcing_receipt_consumption_mapping',
      'project_outsourcing_virtual_outflow_allocation',
      'project_outsourcing_output_cost_allocation', 'project_outsourcing_reconciliation',
      'project_outsourcing_reconciliation_charge', 'project_outsourcing_reconciliation_loss',
      'project_outsourcing_reconciliation_cancel_snapshot', 'project_outsourcing_command_dedup');

  SELECT SHA2(GROUP_CONCAT(CONCAT_WS('|', `TABLE_NAME`, `INDEX_NAME`, `NON_UNIQUE`, `SEQ_IN_INDEX`,
             `COLUMN_NAME`, COALESCE(`SUB_PART`, '<NULL>'), `INDEX_TYPE`)
             ORDER BY `TABLE_NAME`, `INDEX_NAME`, `SEQ_IN_INDEX` SEPARATOR '#~#'), 256)
    INTO v_schema_index_hash
  FROM `information_schema`.`STATISTICS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` IN (
      'project_outsourcing_vendor', 'project_outsourcing_order', 'project_outsourcing_order_item',
      'project_outsourcing_issue', 'project_outsourcing_issue_item', 'project_outsourcing_receipt',
      'project_outsourcing_receipt_item', 'project_outsourcing_receipt_consumption_mapping',
      'project_outsourcing_virtual_outflow_allocation',
      'project_outsourcing_output_cost_allocation', 'project_outsourcing_reconciliation',
      'project_outsourcing_reconciliation_charge', 'project_outsourcing_reconciliation_loss',
      'project_outsourcing_reconciliation_cancel_snapshot', 'project_outsourcing_command_dedup');

  IF v_schema_column_hash <> '554a24fae55ef9a8224afc51778ce6d3615c90456f00c275949d9e9cad004f69' THEN
    SET v_message = CONCAT('outsourcing_schema_shape_conflict columns ', v_schema_column_hash);
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = v_message;
  END IF;
  IF v_schema_index_hash <> '6d186f72be7c522105466ea90ba08c938a2dd27414355597ce47fffd7337d70c' THEN
    SET v_message = CONCAT('outsourcing_schema_shape_conflict indexes ', v_schema_index_hash);
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = v_message;
  END IF;
  SELECT RELEASE_LOCK('project_outsourcing_migration_20260723') INTO v_lock_release;
  SET v_lock_acquired = 0;
  IF COALESCE(v_lock_release, 0) <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'outsourcing_migration_lock_release_failed';
  END IF;
END$$

DELIMITER ;
CALL `project_outsourcing_migration_20260723`();
DROP PROCEDURE IF EXISTS `project_outsourcing_migration_20260723`;
SET @project_outsourcing_migration_failure_sql = IF(
  @project_outsourcing_migration_error IS NULL,
  'DO 0',
  CONCAT('SELECT 1 FROM `', REPLACE(@project_outsourcing_migration_error, '`', '``'), '`')
);
PREPARE project_outsourcing_migration_failure FROM @project_outsourcing_migration_failure_sql;
EXECUTE project_outsourcing_migration_failure;
DEALLOCATE PREPARE project_outsourcing_migration_failure;
