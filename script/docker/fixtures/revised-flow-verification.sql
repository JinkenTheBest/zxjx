USE `ruoyi-vue-pro`;

CREATE TABLE IF NOT EXISTS `project_revised_flow_verification_snapshot` (
  `phase` VARCHAR(32) NOT NULL,
  `total_count` BIGINT NOT NULL,
  `success_count` BIGINT NOT NULL,
  `failure_count` BIGINT NOT NULL,
  `decision_signature` CHAR(64) NOT NULL,
  PRIMARY KEY (`phase`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

DROP PROCEDURE IF EXISTS `verify_revised_flow_assert`;
DROP PROCEDURE IF EXISTS `verify_revised_flow_final_schema_state`;
DROP PROCEDURE IF EXISTS `verify_revised_flow_seed_state`;
DROP PROCEDURE IF EXISTS `verify_revised_flow_fresh`;
DROP PROCEDURE IF EXISTS `verify_revised_flow_valid_first`;
DROP PROCEDURE IF EXISTS `verify_revised_flow_valid_rerun`;
DROP PROCEDURE IF EXISTS `verify_revised_flow_invalid_first`;
DROP PROCEDURE IF EXISTS `verify_revised_flow_invalid_rerun`;

DELIMITER $$

CREATE PROCEDURE `verify_revised_flow_assert`(
  IN p_condition BOOLEAN,
  IN p_message VARCHAR(128)
)
BEGIN
  IF p_condition IS NULL OR p_condition = 0 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = p_message;
  END IF;
END$$

CREATE PROCEDURE `verify_revised_flow_final_schema_state`()
BEGIN
  DECLARE v_count BIGINT DEFAULT 0;
  DECLARE v_index_columns VARCHAR(255);

  SELECT COUNT(*) INTO v_count
  FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND ((`TABLE_NAME` = 'project_base' AND `COLUMN_NAME` = 'acceptance_status'
          AND `COLUMN_TYPE` = 'varchar(32)' AND `IS_NULLABLE` = 'NO'
          AND `COLUMN_DEFAULT` = 'pending')
      OR (`TABLE_NAME` = 'project_base' AND `COLUMN_NAME` = 'contract_id'
          AND `COLUMN_TYPE` = 'bigint' AND `IS_NULLABLE` = 'YES')
      OR (`TABLE_NAME` = 'project_acceptance_record' AND `COLUMN_NAME` = 'batch_qty'
          AND `COLUMN_TYPE` = 'decimal(18,4)' AND `IS_NULLABLE` = 'NO')
      OR (`TABLE_NAME` = 'project_acceptance_record' AND `COLUMN_NAME` = 'acceptance_type'
          AND `COLUMN_TYPE` = 'varchar(32)' AND `IS_NULLABLE` = 'NO'
          AND `COLUMN_DEFAULT` = 'initial')
      OR (`TABLE_NAME` = 'project_acceptance_record' AND `COLUMN_NAME` = 'source_acceptance_id'
          AND `COLUMN_TYPE` = 'bigint' AND `IS_NULLABLE` = 'YES')
      OR (`TABLE_NAME` = 'project_acceptance_record' AND `COLUMN_NAME` = 'rework_id'
          AND `COLUMN_TYPE` = 'bigint' AND `IS_NULLABLE` = 'YES')
      OR (`TABLE_NAME` = 'project_product_inbound_item' AND `COLUMN_NAME` = 'acceptance_record_id'
          AND `COLUMN_TYPE` = 'bigint' AND `IS_NULLABLE` = 'YES'));
  CALL `verify_revised_flow_assert`(v_count = 7, 'VERIFY_FINAL_COLUMN_SHAPES');

  SELECT COUNT(*) INTO v_count
  FROM `information_schema`.`TABLES`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND `TABLE_NAME` IN ('project_contract', 'project_process_handover_review',
                         'project_revised_flow_migration_result');
  CALL `verify_revised_flow_assert`(v_count = 3, 'VERIFY_FINAL_TABLES');

  SELECT GROUP_CONCAT(`COLUMN_NAME` ORDER BY `SEQ_IN_INDEX` SEPARATOR ',') INTO v_index_columns
  FROM `information_schema`.`STATISTICS`
  WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_base'
    AND `INDEX_NAME` = 'idx_project_acceptance_status';
  CALL `verify_revised_flow_assert`(
      v_index_columns = 'acceptance_status,tenant_id', 'VERIFY_FINAL_ACCEPTANCE_STATUS_INDEX');

  SELECT GROUP_CONCAT(`COLUMN_NAME` ORDER BY `SEQ_IN_INDEX` SEPARATOR ',') INTO v_index_columns
  FROM `information_schema`.`STATISTICS`
  WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_base'
    AND `INDEX_NAME` = 'idx_project_contract';
  CALL `verify_revised_flow_assert`(
      v_index_columns = 'contract_id,tenant_id', 'VERIFY_FINAL_CONTRACT_INDEX');

  SELECT GROUP_CONCAT(`COLUMN_NAME` ORDER BY `SEQ_IN_INDEX` SEPARATOR ',') INTO v_index_columns
  FROM `information_schema`.`STATISTICS`
  WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_acceptance_record'
    AND `INDEX_NAME` = 'idx_acceptance_project_type';
  CALL `verify_revised_flow_assert`(
      v_index_columns = 'project_id,acceptance_type,status,tenant_id',
      'VERIFY_FINAL_ACCEPTANCE_TYPE_INDEX');

  SELECT GROUP_CONCAT(`COLUMN_NAME` ORDER BY `SEQ_IN_INDEX` SEPARATOR ',') INTO v_index_columns
  FROM `information_schema`.`STATISTICS`
  WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_acceptance_record'
    AND `INDEX_NAME` = 'idx_acceptance_source';
  CALL `verify_revised_flow_assert`(
      v_index_columns = 'source_acceptance_id,tenant_id', 'VERIFY_FINAL_SOURCE_INDEX');

  SELECT GROUP_CONCAT(`COLUMN_NAME` ORDER BY `SEQ_IN_INDEX` SEPARATOR ',') INTO v_index_columns
  FROM `information_schema`.`STATISTICS`
  WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_acceptance_record'
    AND `INDEX_NAME` = 'idx_acceptance_rework';
  CALL `verify_revised_flow_assert`(
      v_index_columns = 'rework_id,tenant_id', 'VERIFY_FINAL_REWORK_INDEX');

  SELECT GROUP_CONCAT(`COLUMN_NAME` ORDER BY `SEQ_IN_INDEX` SEPARATOR ',') INTO v_index_columns
  FROM `information_schema`.`STATISTICS`
  WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_product_inbound_item'
    AND `INDEX_NAME` = 'idx_product_inbound_item_acceptance';
  CALL `verify_revised_flow_assert`(
      v_index_columns = 'acceptance_record_id,tenant_id', 'VERIFY_FINAL_INBOUND_INDEX');

  SELECT COUNT(*) INTO v_count
  FROM `information_schema`.`ROUTINES`
  WHERE `ROUTINE_SCHEMA` = DATABASE()
    AND `ROUTINE_NAME` IN ('project_revised_flow_lock_20260713',
                           'project_revised_flow_schema_20260713',
                           'project_revised_flow_data_20260713');
  CALL `verify_revised_flow_assert`(v_count = 0, 'VERIFY_FINAL_MIGRATION_ROUTINES');
END$$

CREATE PROCEDURE `verify_revised_flow_seed_state`()
BEGIN
  DECLARE v_count BIGINT DEFAULT 0;
  DECLARE v_distinct_count BIGINT DEFAULT 0;

  SELECT COUNT(*) INTO v_count
  FROM `system_menu`
  WHERE `permission` IN (
      'project:process-handover:query', 'project:process-handover:update',
      'project:contract:query', 'project:contract:create', 'project:contract:update',
      'project:contract:void', 'project:contract:bind', 'project:contract:unbind',
      'project:contract:transfer')
    AND `deleted` = b'0';
  CALL `verify_revised_flow_assert`(v_count = 9, 'VERIFY_SEED_MENU_COUNT');

  SELECT COUNT(*) INTO v_count
  FROM (
    SELECT `permission`
    FROM `system_menu`
    WHERE `permission` IN (
        'project:process-handover:query', 'project:process-handover:update',
        'project:contract:query', 'project:contract:create', 'project:contract:update',
        'project:contract:void', 'project:contract:bind', 'project:contract:unbind',
        'project:contract:transfer')
      AND `deleted` = b'0'
    GROUP BY `permission`
    HAVING COUNT(*) <> 1
  ) duplicated_menu;
  CALL `verify_revised_flow_assert`(v_count = 0, 'VERIFY_SEED_MENU_DUPLICATE');

  SELECT COUNT(*) INTO v_count
  FROM `system_role_menu` rm
  JOIN `system_role` r ON r.`id` = rm.`role_id` AND r.`tenant_id` = rm.`tenant_id`
  JOIN `system_menu` m ON m.`id` = rm.`menu_id`
  WHERE r.`code` IN ('project_leader', 'project_prod_admin', 'project_dispatcher',
                     'project_workshop_manager', 'project_worker')
    AND m.`permission` IN (
        'project:process-handover:query', 'project:process-handover:update',
        'project:contract:query', 'project:contract:create', 'project:contract:update',
        'project:contract:void', 'project:contract:bind', 'project:contract:unbind',
        'project:contract:transfer')
    AND rm.`deleted` = b'0' AND r.`deleted` = b'0' AND m.`deleted` = b'0'
    AND rm.`tenant_id` = 1;
  CALL `verify_revised_flow_assert`(v_count = 28, 'VERIFY_SEED_ROLE_MENU_COUNT');

  SELECT COUNT(*), COUNT(DISTINCT `field_code`)
    INTO v_count, v_distinct_count
  FROM `project_field_def`
  WHERE `object_code` = 'project_contract' AND `tenant_id` = 1 AND `deleted` = b'0';
  CALL `verify_revised_flow_assert`(
      v_count = 5 AND v_distinct_count = 5, 'VERIFY_CONTRACT_FIELD_COUNT');

  SELECT COUNT(*) INTO v_count
  FROM `project_field_def`
  WHERE `object_code` = 'project_contract'
    AND `field_code` IN ('contract_amount', 'total_cost_amount', 'received_amount',
                         'profit_amount', 'profit_rate', 'income_amount')
    AND `tenant_id` = 1 AND `deleted` = b'0';
  CALL `verify_revised_flow_assert`(v_count = 0, 'VERIFY_CONTRACT_FINANCIAL_FIELD');

  SELECT COUNT(*) INTO v_count
  FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_contract'
    AND `COLUMN_NAME` IN ('contract_amount', 'total_cost_amount', 'received_amount',
                          'profit_amount', 'profit_rate', 'income_amount');
  CALL `verify_revised_flow_assert`(v_count = 0, 'VERIFY_CONTRACT_FINANCIAL_COLUMN');

  SELECT COUNT(*), COUNT(DISTINCT ff.`field_code`)
    INTO v_count, v_distinct_count
  FROM `project_form_field_def` ff
  JOIN `project_form_def` f ON f.`id` = ff.`form_id` AND f.`tenant_id` = ff.`tenant_id`
  WHERE f.`form_code` = 'project_acceptance_record_create'
    AND ff.`tenant_id` = 1 AND ff.`deleted` = b'0';
  CALL `verify_revised_flow_assert`(
      v_count = 10 AND v_distinct_count = 10, 'VERIFY_ACCEPTANCE_FORM_FIELDS');

  SELECT COUNT(*) INTO v_count
  FROM `project_form_group_def` g
  JOIN `project_form_def` f ON f.`id` = g.`form_id` AND f.`tenant_id` = g.`tenant_id`
  WHERE f.`form_code` = 'project_acceptance_record_create'
    AND g.`group_code` = 'base' AND g.`group_name` = '分批验收信息'
    AND g.`tenant_id` = 1 AND g.`deleted` = b'0';
  CALL `verify_revised_flow_assert`(v_count = 1, 'VERIFY_ACCEPTANCE_FORM_GROUP');

  SELECT COUNT(*) INTO v_count
  FROM `project_form_field_def` ff
  JOIN `project_form_def` f ON f.`id` = ff.`form_id` AND f.`tenant_id` = ff.`tenant_id`
  WHERE f.`form_code` = 'project_acceptance_record_create'
    AND ((ff.`field_code` = 'project_id' AND ff.`label` = '订单/项目' AND ff.`sort_no` = 20)
      OR (ff.`field_code` = 'status' AND ff.`placeholder` = '系统计算' AND ff.`sort_no` = 90)
      OR (ff.`field_code` = 'result' AND ff.`placeholder` = '系统计算' AND ff.`sort_no` = 100))
    AND ff.`tenant_id` = 1 AND ff.`deleted` = b'0';
  CALL `verify_revised_flow_assert`(v_count = 3, 'VERIFY_ACCEPTANCE_FORM_LAYOUT');

  SELECT COUNT(*), COUNT(DISTINCT c.`field_code`)
    INTO v_count, v_distinct_count
  FROM `project_list_column_def` c
  JOIN `project_list_view_def` v ON v.`id` = c.`view_id` AND v.`tenant_id` = c.`tenant_id`
  WHERE v.`view_code` = 'project_acceptance_record_list'
    AND c.`tenant_id` = 1 AND c.`deleted` = b'0';
  CALL `verify_revised_flow_assert`(
      v_count = 8 AND v_distinct_count = 8, 'VERIFY_ACCEPTANCE_LIST_COLUMNS');

  SELECT COUNT(*) INTO v_count
  FROM `project_list_column_def` c
  JOIN `project_list_view_def` v ON v.`id` = c.`view_id` AND v.`tenant_id` = c.`tenant_id`
  WHERE v.`view_code` = 'project_acceptance_record_list'
    AND ((c.`field_code` = 'project_id' AND c.`title` = '订单/项目' AND c.`sort_no` = 20)
      OR (c.`field_code` = 'status' AND c.`width` = 110 AND c.`sort_no` = 70)
      OR (c.`field_code` = 'result' AND c.`width` = 110 AND c.`sort_no` = 80))
    AND c.`tenant_id` = 1 AND c.`deleted` = b'0';
  CALL `verify_revised_flow_assert`(v_count = 3, 'VERIFY_ACCEPTANCE_LIST_LAYOUT');

  SELECT COUNT(*) INTO v_count
  FROM (
    SELECT `object_code`, COUNT(*) AS `field_count`, COUNT(DISTINCT `field_code`) AS `distinct_count`
    FROM `project_field_def`
    WHERE `object_code` IN ('project_process_handover_review', 'project_product_inbound_item',
                            'project_contract')
      AND `tenant_id` = 1 AND `deleted` = b'0'
    GROUP BY `object_code`
    HAVING (`object_code` = 'project_process_handover_review'
            AND `field_count` = 13 AND `distinct_count` = 13)
        OR (`object_code` = 'project_product_inbound_item'
            AND `field_count` = 6 AND `distinct_count` = 6)
        OR (`object_code` = 'project_contract'
            AND `field_count` = 5 AND `distinct_count` = 5)
  ) exact_objects;
  CALL `verify_revised_flow_assert`(v_count = 3, 'VERIFY_REVISED_OBJECT_FIELDS');

  SELECT COUNT(*) INTO v_count
  FROM (
    SELECT f.`form_code`, COUNT(*) AS `field_count`, COUNT(DISTINCT ff.`field_code`) AS `distinct_count`
    FROM `project_form_def` f
    JOIN `project_form_field_def` ff
      ON ff.`form_id` = f.`id` AND ff.`tenant_id` = f.`tenant_id` AND ff.`deleted` = b'0'
    WHERE f.`form_code` IN ('project_process_handover_review_review',
                            'project_product_inbound_item_create', 'project_contract_create')
      AND f.`tenant_id` = 1 AND f.`deleted` = b'0'
    GROUP BY f.`form_code`
    HAVING (f.`form_code` = 'project_process_handover_review_review'
            AND `field_count` = 8 AND `distinct_count` = 8)
        OR (f.`form_code` = 'project_product_inbound_item_create'
            AND `field_count` = 6 AND `distinct_count` = 6)
        OR (f.`form_code` = 'project_contract_create'
            AND `field_count` = 5 AND `distinct_count` = 5)
  ) exact_forms;
  CALL `verify_revised_flow_assert`(v_count = 3, 'VERIFY_REVISED_FORM_FIELDS');

  SELECT COUNT(*) INTO v_count
  FROM (
    SELECT v.`view_code`, COUNT(*) AS `column_count`, COUNT(DISTINCT c.`field_code`) AS `distinct_count`
    FROM `project_list_view_def` v
    JOIN `project_list_column_def` c
      ON c.`view_id` = v.`id` AND c.`tenant_id` = v.`tenant_id` AND c.`deleted` = b'0'
    WHERE v.`view_code` IN ('project_process_handover_review_list',
                            'project_product_inbound_item_list', 'project_contract_list')
      AND v.`tenant_id` = 1 AND v.`deleted` = b'0'
    GROUP BY v.`view_code`
    HAVING (v.`view_code` = 'project_process_handover_review_list'
            AND `column_count` = 8 AND `distinct_count` = 8)
        OR (v.`view_code` = 'project_product_inbound_item_list'
            AND `column_count` = 5 AND `distinct_count` = 5)
        OR (v.`view_code` = 'project_contract_list'
            AND `column_count` = 3 AND `distinct_count` = 3)
  ) exact_lists;
  CALL `verify_revised_flow_assert`(v_count = 3, 'VERIFY_REVISED_LIST_COLUMNS');
END$$

CREATE PROCEDURE `verify_revised_flow_fresh`()
BEGIN
  DECLARE v_count BIGINT DEFAULT 0;

  CALL `verify_revised_flow_seed_state`();
  CALL `verify_revised_flow_final_schema_state`();

  SELECT COUNT(*) INTO v_count FROM `project_revised_flow_migration_result`;
  CALL `verify_revised_flow_assert`(v_count = 0, 'VERIFY_FRESH_RESULT_EMPTY');

  SELECT 'VERIFY_REVISED_FLOW_FRESH_OK' AS `verification_result`;
END$$

CREATE PROCEDURE `verify_revised_flow_valid_first`()
BEGIN
  DECLARE v_count BIGINT DEFAULT 0;
  DECLARE v_success BIGINT DEFAULT 0;
  DECLARE v_failure BIGINT DEFAULT 0;
  DECLARE v_signature CHAR(64);

  SET SESSION group_concat_max_len = 1000000;
  CALL `verify_revised_flow_seed_state`();
  CALL `verify_revised_flow_final_schema_state`();

  SELECT COUNT(*) INTO v_count FROM `project_acceptance_record`;
  CALL `verify_revised_flow_assert`(v_count = 16, 'VERIFY_VALID_NO_SYNTHETIC_ACCEPTANCE');

  SELECT COUNT(*) INTO v_count
  FROM `project_acceptance_record`
  WHERE (`id` = 91602 AND `acceptance_type` = 'reinspection'
         AND `source_acceptance_id` = 91601 AND `rework_id` = 91651)
     OR (`id` = 91601 AND `acceptance_type` = 'initial'
         AND `source_acceptance_id` IS NULL AND `rework_id` IS NULL);
  CALL `verify_revised_flow_assert`(v_count = 2, 'VERIFY_VALID_CLASSIFICATION');

  SELECT COUNT(*) INTO v_count
  FROM `project_acceptance_record`
  WHERE (`id` = 91201 AND `batch_qty` = 2 AND `status` = 'unqualified'
         AND `result` = 'unqualified')
     OR (`id` = 91202 AND `batch_qty` = 1 AND `status` = 'voided'
         AND `result` = 'qualified')
     OR (`id` = 91801 AND `batch_qty` = 5 AND `status` = 'mixed' AND `result` = 'mixed')
     OR (`id` IN (92501, 92502) AND `batch_qty` = 0 AND `status` = 'legacy_pending'
         AND `result` = 'legacy_result');
  CALL `verify_revised_flow_assert`(v_count = 5, 'VERIFY_VALID_QUANTITY_STATUS');

  SELECT COUNT(*) INTO v_count
  FROM `project_base`
  WHERE (`id` = 91001 AND `acceptance_status` = 'pending')
     OR (`id` = 91002 AND `acceptance_status` = 'partial')
     OR (`id` = 91003 AND `acceptance_status` = 'completed')
     OR (`id` IN (91004, 91005) AND `acceptance_status` = 'pending');
  CALL `verify_revised_flow_assert`(v_count = 5, 'VERIFY_VALID_PROGRESS');

  SELECT COUNT(*) INTO v_count
  FROM `project_product_inbound_item`
  WHERE (`id` = 94007 AND `acceptance_record_id` = 91701)
     OR (`id` IN (94008, 94009, 94010, 94011) AND `acceptance_record_id` IS NULL)
     OR (`id` = 94120 AND `acceptance_record_id` = 92201)
     OR (`id` = 94131 AND `acceptance_record_id` = 92301)
     OR (`id` = 94132 AND `acceptance_record_id` IS NULL)
     OR (`id` = 94140 AND `acceptance_record_id` = 92401)
     OR (`id` IN (94141, 94150) AND `acceptance_record_id` IS NULL);
  CALL `verify_revised_flow_assert`(v_count = 11, 'VERIFY_VALID_INBOUND_LINKS');

  SELECT COUNT(*) INTO v_count
  FROM `project_revised_flow_migration_result`
  WHERE `source_table` = 'project_product_inbound_item.allocation'
    AND ((`source_id` = 94007 AND `decision_code` = 'INBOUND_ACCEPTANCE_LINKED'
          AND `target_id` = 91701)
      OR (`source_id` = 94008 AND `decision_code` = 'MULTIPLE_CANDIDATES')
      OR (`source_id` = 94009 AND `decision_code` = 'INSUFFICIENT_CAPACITY')
      OR (`source_id` = 94010 AND `decision_code` = 'NO_CANDIDATE')
      OR (`source_id` = 94011 AND `decision_code` = 'INVALID_INBOUND_QUANTITY')
      OR (`source_id` = 94131 AND `decision_code` = 'INBOUND_ACCEPTANCE_LINKED'
          AND `target_id` = 92301)
      OR (`source_id` IN (94132, 94141) AND `decision_code` = 'INSUFFICIENT_CAPACITY')
      OR (`source_id` = 94150 AND `decision_code` = 'INBOUND_HEADER_INVALID'));
  CALL `verify_revised_flow_assert`(v_count = 9, 'VERIFY_VALID_INBOUND_DECISIONS');

  SELECT COUNT(*) INTO v_count
  FROM `project_revised_flow_migration_result`
  WHERE `source_table` = 'project_product_inbound_item.allocation'
    AND `source_id` IN (94120, 94140);
  CALL `verify_revised_flow_assert`(v_count = 0, 'VERIFY_VALID_PRELINKED_UNCHANGED');

  SELECT COUNT(*), COALESCE(SUM(`decision_status` = 'SUCCESS'), 0),
         COALESCE(SUM(`decision_status` = 'FAILURE'), 0),
         SHA2(GROUP_CONCAT(CONCAT_WS(':', `source_table`, `source_id`, `decision_status`,
                                    `decision_code`, COALESCE(`target_id`, -1))
                           ORDER BY `source_table`, `source_id` SEPARATOR '|'), 256)
    INTO v_count, v_success, v_failure, v_signature
  FROM `project_revised_flow_migration_result`
  WHERE `migration_code` = 'REVISED_FLOW_20260713';
  CALL `verify_revised_flow_assert`(
      v_count = 56 AND v_success = 45 AND v_failure = 11, 'VERIFY_VALID_RESULT_COUNTS');

  REPLACE INTO `project_revised_flow_verification_snapshot`
      (`phase`, `total_count`, `success_count`, `failure_count`, `decision_signature`)
  VALUES ('valid', v_count, v_success, v_failure, v_signature);

  UPDATE `project_base` SET `contract_id` = 777 WHERE `id` = 91001;
  UPDATE `project_base`
  SET `acceptance_status` = 'manual_hold'
  WHERE `id` IN (91004, 91005);

  SELECT 'VERIFY_REVISED_FLOW_VALID_FIRST_OK' AS `verification_result`;
END$$

CREATE PROCEDURE `verify_revised_flow_valid_rerun`()
BEGIN
  DECLARE v_count BIGINT DEFAULT 0;
  DECLARE v_success BIGINT DEFAULT 0;
  DECLARE v_failure BIGINT DEFAULT 0;
  DECLARE v_signature CHAR(64);
  DECLARE v_expected_signature CHAR(64);

  SET SESSION group_concat_max_len = 1000000;

  SELECT COUNT(*), COALESCE(SUM(`decision_status` = 'SUCCESS'), 0),
         COALESCE(SUM(`decision_status` = 'FAILURE'), 0),
         SHA2(GROUP_CONCAT(CONCAT_WS(':', `source_table`, `source_id`, `decision_status`,
                                    `decision_code`, COALESCE(`target_id`, -1))
                           ORDER BY `source_table`, `source_id` SEPARATOR '|'), 256)
    INTO v_count, v_success, v_failure, v_signature
  FROM `project_revised_flow_migration_result`
  WHERE `migration_code` = 'REVISED_FLOW_20260713';

  SELECT `decision_signature` INTO v_expected_signature
  FROM `project_revised_flow_verification_snapshot` WHERE `phase` = 'valid';
  CALL `verify_revised_flow_assert`(
      v_count = 56 AND v_success = 45 AND v_failure = 11
      AND v_signature = v_expected_signature, 'VERIFY_VALID_RERUN_RESULTS');

  SELECT COUNT(*) INTO v_count
  FROM `project_base`
  WHERE (`id` = 91001 AND `contract_id` = 777)
     OR (`id` IN (91004, 91005) AND `acceptance_status` = 'manual_hold');
  CALL `verify_revised_flow_assert`(v_count = 3, 'VERIFY_VALID_RERUN_PRESERVE');

  SELECT COUNT(*) INTO v_count
  FROM `project_product_inbound_item`
  WHERE (`id` = 94131 AND `acceptance_record_id` = 92301)
     OR (`id` = 94132 AND `acceptance_record_id` IS NULL);
  CALL `verify_revised_flow_assert`(v_count = 2, 'VERIFY_VALID_RERUN_WINNER');

  SELECT COUNT(*) INTO v_count FROM `project_acceptance_record`;
  CALL `verify_revised_flow_assert`(v_count = 16, 'VERIFY_VALID_RERUN_NO_SYNTHETIC');

  SELECT 'VERIFY_REVISED_FLOW_VALID_RERUN_OK' AS `verification_result`;
END$$

CREATE PROCEDURE `verify_revised_flow_invalid_first`()
BEGIN
  DECLARE v_count BIGINT DEFAULT 0;
  DECLARE v_success BIGINT DEFAULT 0;
  DECLARE v_failure BIGINT DEFAULT 0;
  DECLARE v_signature CHAR(64);
  DECLARE v_index_columns VARCHAR(255);

  SET SESSION group_concat_max_len = 1000000;

  SELECT COUNT(*) INTO v_count
  FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_acceptance_record'
    AND `COLUMN_NAME` = 'acceptance_type' AND `COLUMN_TYPE` = 'varchar(32)'
    AND `IS_NULLABLE` = 'YES';
  CALL `verify_revised_flow_assert`(v_count = 1, 'VERIFY_INVALID_TYPE_NULLABLE');

  SELECT COUNT(*) INTO v_count
  FROM `project_acceptance_record`
  WHERE `id` IN (95101, 95111, 95112, 95201, 95211, 95301)
    AND `acceptance_type` IS NULL AND `source_acceptance_id` IS NULL AND `rework_id` IS NULL
    AND `batch_qty` = 0 AND `status` = 'legacy_pending' AND `result` = 'legacy_result';
  CALL `verify_revised_flow_assert`(v_count = 6, 'VERIFY_INVALID_ROWS_UNCHANGED');

  SELECT COUNT(*) INTO v_count FROM `project_acceptance_record`;
  CALL `verify_revised_flow_assert`(v_count = 6, 'VERIFY_INVALID_NO_SYNTHETIC');

  SELECT COUNT(*) INTO v_count
  FROM `project_revised_flow_migration_result`
  WHERE `source_table` = 'project_acceptance_record.classification'
    AND ((`source_id` = 95101 AND `decision_code` = 'REINSPECTION_SOURCE_AMBIGUOUS')
      OR (`source_id` = 95201 AND `decision_code` = 'REINSPECTION_SOURCE_CROSS_PROJECT')
      OR (`source_id` = 95301 AND `decision_code` = 'REINSPECTION_SOURCE_MISSING'))
    AND `decision_status` = 'FAILURE';
  CALL `verify_revised_flow_assert`(v_count = 3, 'VERIFY_INVALID_REASON_PRECEDENCE');

  SELECT COUNT(*) INTO v_count
  FROM `project_revised_flow_migration_result`
  WHERE `source_table` = 'project_acceptance_record.classification'
    AND `source_id` IN (95111, 95112, 95211)
    AND `decision_status` = 'SUCCESS' AND `decision_code` = 'CLASSIFIED_INITIAL';
  CALL `verify_revised_flow_assert`(v_count = 3, 'VERIFY_INVALID_SUCCESS_DIAGNOSTICS');

  SELECT COUNT(*) INTO v_count
  FROM `project_revised_flow_migration_result`
  WHERE `source_table` IN ('project_acceptance_record.quantity',
                           'project_base.acceptance_status',
                           'project_product_inbound_item.allocation');
  CALL `verify_revised_flow_assert`(v_count = 0, 'VERIFY_INVALID_STOPPED_BEFORE_DATA');

  SELECT COUNT(*) INTO v_count
  FROM `information_schema`.`STATISTICS`
  WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_acceptance_record'
    AND `INDEX_NAME` = 'idx_acceptance_project_type';
  CALL `verify_revised_flow_assert`(v_count = 0, 'VERIFY_INVALID_FINAL_INDEX_ABSENT');

  SELECT COUNT(*) INTO v_count
  FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_product_inbound_item'
    AND `COLUMN_NAME` = 'acceptance_record_id' AND `COLUMN_TYPE` = 'bigint'
    AND `IS_NULLABLE` = 'YES';
  CALL `verify_revised_flow_assert`(v_count = 1, 'VERIFY_INVALID_INBOUND_COLUMN_ADDED');

  SELECT GROUP_CONCAT(`COLUMN_NAME` ORDER BY `SEQ_IN_INDEX` SEPARATOR ',') INTO v_index_columns
  FROM `information_schema`.`STATISTICS`
  WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_product_inbound_item'
    AND `INDEX_NAME` = 'idx_product_inbound_item_acceptance';
  CALL `verify_revised_flow_assert`(
      v_index_columns = 'acceptance_record_id,tenant_id', 'VERIFY_INVALID_INBOUND_INDEX_ADDED');

  SELECT COUNT(*) INTO v_count
  FROM `system_menu`
  WHERE ((`id` = 7927 AND `component` = 'project/processHandover/index')
      OR (`id` = 7918 AND `component` = 'project/acceptanceRecord/index')
      OR (`id` = 7906 AND `component` = 'project/productInbound/index'))
    AND `deleted` = b'0';
  CALL `verify_revised_flow_assert`(v_count = 3, 'VERIFY_INVALID_MENU_UNCHANGED');

  SELECT COUNT(*) INTO v_count
  FROM `project_base`
  WHERE `id` IN (91101, 91102, 91103) AND `contract_id` IS NULL;
  CALL `verify_revised_flow_assert`(v_count = 3, 'VERIFY_INVALID_CONTRACT_UNASSIGNED');

  SELECT COUNT(*), COALESCE(SUM(`decision_status` = 'SUCCESS'), 0),
         COALESCE(SUM(`decision_status` = 'FAILURE'), 0),
         SHA2(GROUP_CONCAT(CONCAT_WS(':', `source_table`, `source_id`, `decision_status`,
                                    `decision_code`, COALESCE(`target_id`, -1))
                           ORDER BY `source_table`, `source_id` SEPARATOR '|'), 256)
    INTO v_count, v_success, v_failure, v_signature
  FROM `project_revised_flow_migration_result`
  WHERE `migration_code` = 'REVISED_FLOW_20260713';
  CALL `verify_revised_flow_assert`(
      v_count = 6 AND v_success = 3 AND v_failure = 3, 'VERIFY_INVALID_RESULT_COUNTS');

  REPLACE INTO `project_revised_flow_verification_snapshot`
      (`phase`, `total_count`, `success_count`, `failure_count`, `decision_signature`)
  VALUES ('invalid', v_count, v_success, v_failure, v_signature);

  SELECT IS_FREE_LOCK('project_revised_flow_20260713') INTO v_count;
  CALL `verify_revised_flow_assert`(v_count = 1, 'VERIFY_INVALID_LOCK_RELEASED');

  SELECT 'VERIFY_REVISED_FLOW_INVALID_FIRST_OK' AS `verification_result`;
END$$

CREATE PROCEDURE `verify_revised_flow_invalid_rerun`()
BEGIN
  DECLARE v_count BIGINT DEFAULT 0;
  DECLARE v_success BIGINT DEFAULT 0;
  DECLARE v_failure BIGINT DEFAULT 0;
  DECLARE v_signature CHAR(64);
  DECLARE v_expected_signature CHAR(64);

  SET SESSION group_concat_max_len = 1000000;

  SELECT COUNT(*), COALESCE(SUM(`decision_status` = 'SUCCESS'), 0),
         COALESCE(SUM(`decision_status` = 'FAILURE'), 0),
         SHA2(GROUP_CONCAT(CONCAT_WS(':', `source_table`, `source_id`, `decision_status`,
                                    `decision_code`, COALESCE(`target_id`, -1))
                           ORDER BY `source_table`, `source_id` SEPARATOR '|'), 256)
    INTO v_count, v_success, v_failure, v_signature
  FROM `project_revised_flow_migration_result`
  WHERE `migration_code` = 'REVISED_FLOW_20260713';

  SELECT `decision_signature` INTO v_expected_signature
  FROM `project_revised_flow_verification_snapshot` WHERE `phase` = 'invalid';
  CALL `verify_revised_flow_assert`(
      v_count = 6 AND v_success = 3 AND v_failure = 3
      AND v_signature = v_expected_signature, 'VERIFY_INVALID_RERUN_RESULTS');

  SELECT COUNT(*) INTO v_count
  FROM `project_acceptance_record`
  WHERE `id` IN (95101, 95111, 95112, 95201, 95211, 95301)
    AND `acceptance_type` IS NULL AND `source_acceptance_id` IS NULL AND `rework_id` IS NULL
    AND `batch_qty` = 0 AND `status` = 'legacy_pending' AND `result` = 'legacy_result';
  CALL `verify_revised_flow_assert`(v_count = 6, 'VERIFY_INVALID_RERUN_UNCHANGED');

  SELECT COUNT(*) INTO v_count
  FROM `project_revised_flow_migration_result`
  WHERE `source_table` IN ('project_acceptance_record.quantity',
                           'project_base.acceptance_status',
                           'project_product_inbound_item.allocation');
  CALL `verify_revised_flow_assert`(v_count = 0, 'VERIFY_INVALID_RERUN_STOPPED');

  SELECT COUNT(*) INTO v_count
  FROM `system_menu`
  WHERE ((`id` = 7927 AND `component` = 'project/processHandover/index')
      OR (`id` = 7918 AND `component` = 'project/acceptanceRecord/index')
      OR (`id` = 7906 AND `component` = 'project/productInbound/index'))
    AND `deleted` = b'0';
  CALL `verify_revised_flow_assert`(v_count = 3, 'VERIFY_INVALID_RERUN_MENU_UNCHANGED');

  SELECT IS_FREE_LOCK('project_revised_flow_20260713') INTO v_count;
  CALL `verify_revised_flow_assert`(v_count = 1, 'VERIFY_INVALID_RERUN_LOCK_RELEASED');

  SELECT 'VERIFY_REVISED_FLOW_INVALID_RERUN_OK' AS `verification_result`;
END$$

DELIMITER ;
