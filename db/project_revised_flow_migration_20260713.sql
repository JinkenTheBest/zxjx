-- Revised project-flow upgrade migration (2026-07-13).
-- Run db/schema.sql for a fresh installation. This file upgrades an existing project schema,
-- classifies historical facts, and records every migration decision durably.
-- Run this one-time artifact in a maintenance window with application writes stopped.

SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS `project_revised_flow_migration_result` (
  `migration_code` VARCHAR(64) NOT NULL COMMENT 'Migration identifier',
  `source_table` VARCHAR(96) NOT NULL COMMENT 'Physical source plus decision stage',
  `source_id` BIGINT NOT NULL COMMENT 'Source row ID',
  `project_id` BIGINT NULL COMMENT 'Project ID when available',
  `tenant_id` BIGINT NOT NULL DEFAULT 0 COMMENT 'Tenant ID',
  `decision_status` VARCHAR(16) NOT NULL COMMENT 'SUCCESS or FAILURE',
  `decision_code` VARCHAR(64) NOT NULL COMMENT 'Stable decision or failure code',
  `target_id` BIGINT NULL COMMENT 'Selected target row ID',
  `detail` VARCHAR(1000) NULL COMMENT 'Deterministic diagnostic detail',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`migration_code`, `source_table`, `source_id`),
  KEY `idx_revised_flow_migration_status` (`migration_code`, `decision_status`, `tenant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='Durable revised-flow migration decisions';

DROP PROCEDURE IF EXISTS `project_revised_flow_lock_20260713`;
DELIMITER $$

CREATE PROCEDURE `project_revised_flow_lock_20260713`()
BEGIN
  DECLARE v_lock_acquired INT DEFAULT 0;

  SELECT GET_LOCK('project_revised_flow_20260713', 0) INTO v_lock_acquired;
  IF COALESCE(v_lock_acquired, 0) <> 1 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'REVISED_FLOW_MIGRATION_ALREADY_RUNNING';
  END IF;
END$$

DELIMITER ;
CALL `project_revised_flow_lock_20260713`();
DROP PROCEDURE IF EXISTS `project_revised_flow_lock_20260713`;

DROP PROCEDURE IF EXISTS `project_revised_flow_schema_20260713`;
DELIMITER $$

CREATE PROCEDURE `project_revised_flow_schema_20260713`()
BEGIN
  DECLARE v_shape_count BIGINT DEFAULT 0;
  DECLARE v_index_columns VARCHAR(255);
  DECLARE v_lock_release INT DEFAULT 0;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    SELECT RELEASE_LOCK('project_revised_flow_20260713') INTO v_lock_release;
    RESIGNAL;
  END;

  IF NOT EXISTS (
    SELECT 1 FROM `information_schema`.`TABLES`
    WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_base'
  ) OR NOT EXISTS (
    SELECT 1 FROM `information_schema`.`TABLES`
    WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_acceptance_record'
  ) OR NOT EXISTS (
    SELECT 1 FROM `information_schema`.`TABLES`
    WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_rework_record'
  ) OR NOT EXISTS (
    SELECT 1 FROM `information_schema`.`TABLES`
    WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_product_inbound'
  ) OR NOT EXISTS (
    SELECT 1 FROM `information_schema`.`TABLES`
    WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_product_inbound_item'
  ) THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'REVISED_FLOW_BASE_SCHEMA_MISSING: run db/schema.sql before migration';
  END IF;

  SELECT COUNT(*) INTO v_shape_count
  FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND ((`TABLE_NAME` = 'project_base'
          AND `COLUMN_NAME` IN ('id', 'product_qty', 'status', 'deleted', 'tenant_id'))
      OR (`TABLE_NAME` = 'project_acceptance_record'
          AND `COLUMN_NAME` IN ('id', 'project_id', 'status', 'result', 'qualified_qty',
                                'unqualified_qty', 'deleted', 'tenant_id'))
      OR (`TABLE_NAME` = 'project_rework_record'
          AND `COLUMN_NAME` IN ('id', 'project_id', 'acceptance_id', 'verify_acceptance_id',
                                'deleted', 'tenant_id'))
      OR (`TABLE_NAME` = 'project_product_inbound'
          AND `COLUMN_NAME` IN ('id', 'project_id', 'deleted', 'tenant_id'))
      OR (`TABLE_NAME` = 'project_product_inbound_item'
          AND `COLUMN_NAME` IN ('id', 'inbound_id', 'qty', 'deleted', 'tenant_id')));
  IF v_shape_count <> 28 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'REVISED_FLOW_SCHEMA_SHAPE_INVALID: required legacy columns';
  END IF;

  CREATE TABLE IF NOT EXISTS `project_contract` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT 'ID',
    `contract_no` VARCHAR(64) NOT NULL COMMENT '合同编号',
    `attachment_urls` JSON NULL COMMENT '附件 URL 列表',
    `status` VARCHAR(32) NOT NULL DEFAULT 'active' COMMENT '合同状态',
    `custom_data` JSON NULL COMMENT '扩展字段',
    `remark` VARCHAR(500) NULL COMMENT '备注',
    `creator` VARCHAR(64) NULL COMMENT '创建者',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updater` VARCHAR(64) NULL COMMENT '更新者',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` BIT(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
    `tenant_id` BIGINT NOT NULL DEFAULT 0 COMMENT '租户编号',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_project_contract_no` (`contract_no`, `tenant_id`),
    KEY `idx_project_contract_status` (`status`, `tenant_id`)
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='项目合同';

  CREATE TABLE IF NOT EXISTS `project_process_handover_review` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT 'ID',
    `project_id` BIGINT NOT NULL COMMENT '项目 ID',
    `previous_task_id` BIGINT NOT NULL COMMENT '上道工序任务 ID',
    `next_task_id` BIGINT NOT NULL COMMENT '下道工序任务 ID',
    `review_round` INT NOT NULL COMMENT '审核轮次',
    `status` VARCHAR(32) NOT NULL COMMENT '审核状态',
    `submitted_by` BIGINT NOT NULL COMMENT '提交人',
    `submitted_at` DATETIME NOT NULL COMMENT '提交时间',
    `reviewer_user_id` BIGINT NOT NULL COMMENT '审核人快照',
    `reviewed_at` DATETIME NULL COMMENT '审核时间',
    `reject_reason` VARCHAR(500) NULL COMMENT '驳回原因',
    `attachment_urls` JSON NULL COMMENT '交接附件 URL 列表',
    `remark` VARCHAR(500) NULL COMMENT '提交备注',
    `review_remark` VARCHAR(500) NULL COMMENT '审核备注',
    `creator` VARCHAR(64) NULL COMMENT '创建者',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updater` VARCHAR(64) NULL COMMENT '更新者',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` BIT(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
    `tenant_id` BIGINT NOT NULL DEFAULT 0 COMMENT '租户编号',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_process_handover_round` (`previous_task_id`, `next_task_id`, `review_round`, `tenant_id`),
    KEY `idx_process_handover_reviewer` (`reviewer_user_id`, `status`, `tenant_id`),
    KEY `idx_process_handover_next` (`next_task_id`, `status`, `tenant_id`),
    KEY `idx_process_handover_project` (`project_id`, `previous_task_id`, `tenant_id`)
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='项目工序交接审核';

  IF NOT EXISTS (
    SELECT 1 FROM `information_schema`.`COLUMNS`
    WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_base'
      AND `COLUMN_NAME` = 'acceptance_status'
  ) THEN
    ALTER TABLE `project_base`
      ADD COLUMN `acceptance_status` VARCHAR(32) NOT NULL DEFAULT 'pending' COMMENT '验收进度'
      AFTER `status`;
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM `information_schema`.`COLUMNS`
    WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_base'
      AND `COLUMN_NAME` = 'contract_id'
  ) THEN
    ALTER TABLE `project_base`
      ADD COLUMN `contract_id` BIGINT NULL COMMENT '归集合同 ID'
      AFTER `acceptance_status`;
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM `information_schema`.`STATISTICS`
    WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_base'
      AND `INDEX_NAME` = 'idx_project_acceptance_status'
  ) THEN
    ALTER TABLE `project_base`
      ADD KEY `idx_project_acceptance_status` (`acceptance_status`, `tenant_id`);
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM `information_schema`.`STATISTICS`
    WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_base'
      AND `INDEX_NAME` = 'idx_project_contract'
  ) THEN
    ALTER TABLE `project_base`
      ADD KEY `idx_project_contract` (`contract_id`, `tenant_id`);
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM `information_schema`.`COLUMNS`
    WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_acceptance_record'
      AND `COLUMN_NAME` = 'batch_qty'
  ) THEN
    ALTER TABLE `project_acceptance_record`
      ADD COLUMN `batch_qty` DECIMAL(18,4) NOT NULL DEFAULT 0 COMMENT '本次验收数量'
      AFTER `process_task_id`;
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM `information_schema`.`COLUMNS`
    WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_acceptance_record'
      AND `COLUMN_NAME` = 'acceptance_type'
  ) THEN
    ALTER TABLE `project_acceptance_record`
      ADD COLUMN `acceptance_type` VARCHAR(32) NULL DEFAULT NULL COMMENT '验收类型'
      AFTER `batch_qty`;
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM `information_schema`.`COLUMNS`
    WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_acceptance_record'
      AND `COLUMN_NAME` = 'source_acceptance_id'
  ) THEN
    ALTER TABLE `project_acceptance_record`
      ADD COLUMN `source_acceptance_id` BIGINT NULL COMMENT '直接来源验收记录 ID'
      AFTER `acceptance_type`;
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM `information_schema`.`COLUMNS`
    WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_acceptance_record'
      AND `COLUMN_NAME` = 'rework_id'
  ) THEN
    ALTER TABLE `project_acceptance_record`
      ADD COLUMN `rework_id` BIGINT NULL COMMENT '关联返修记录 ID'
      AFTER `source_acceptance_id`;
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM `information_schema`.`STATISTICS`
    WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_acceptance_record'
      AND `INDEX_NAME` = 'idx_acceptance_source'
  ) THEN
    ALTER TABLE `project_acceptance_record`
      ADD KEY `idx_acceptance_source` (`source_acceptance_id`, `tenant_id`);
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM `information_schema`.`STATISTICS`
    WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_acceptance_record'
      AND `INDEX_NAME` = 'idx_acceptance_rework'
  ) THEN
    ALTER TABLE `project_acceptance_record`
      ADD KEY `idx_acceptance_rework` (`rework_id`, `tenant_id`);
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM `information_schema`.`COLUMNS`
    WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_product_inbound_item'
      AND `COLUMN_NAME` = 'acceptance_record_id'
  ) THEN
    ALTER TABLE `project_product_inbound_item`
      ADD COLUMN `acceptance_record_id` BIGINT NULL COMMENT 'Acceptance record ID'
      AFTER `inbound_id`;
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM `information_schema`.`STATISTICS`
    WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_product_inbound_item'
      AND `INDEX_NAME` = 'idx_product_inbound_item_acceptance'
  ) THEN
    ALTER TABLE `project_product_inbound_item`
      ADD KEY `idx_product_inbound_item_acceptance` (`acceptance_record_id`, `tenant_id`);
  END IF;

  SELECT COUNT(*) INTO v_shape_count
  FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND ((`TABLE_NAME` = 'project_base' AND `COLUMN_NAME` = 'acceptance_status'
          AND `COLUMN_TYPE` = 'varchar(32)' AND `IS_NULLABLE` = 'NO')
      OR (`TABLE_NAME` = 'project_base' AND `COLUMN_NAME` = 'contract_id'
          AND `COLUMN_TYPE` = 'bigint' AND `IS_NULLABLE` = 'YES')
      OR (`TABLE_NAME` = 'project_acceptance_record' AND `COLUMN_NAME` = 'batch_qty'
          AND `COLUMN_TYPE` = 'decimal(18,4)' AND `IS_NULLABLE` = 'NO')
      OR (`TABLE_NAME` = 'project_acceptance_record' AND `COLUMN_NAME` = 'acceptance_type'
          AND `COLUMN_TYPE` = 'varchar(32)')
      OR (`TABLE_NAME` = 'project_acceptance_record' AND `COLUMN_NAME` = 'source_acceptance_id'
          AND `COLUMN_TYPE` = 'bigint' AND `IS_NULLABLE` = 'YES')
      OR (`TABLE_NAME` = 'project_acceptance_record' AND `COLUMN_NAME` = 'rework_id'
          AND `COLUMN_TYPE` = 'bigint' AND `IS_NULLABLE` = 'YES')
      OR (`TABLE_NAME` = 'project_product_inbound_item' AND `COLUMN_NAME` = 'acceptance_record_id'
          AND `COLUMN_TYPE` = 'bigint' AND `IS_NULLABLE` = 'YES'));
  IF v_shape_count <> 7 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'REVISED_FLOW_SCHEMA_SHAPE_INVALID: target columns';
  END IF;

  SELECT COUNT(*) INTO v_shape_count
  FROM `information_schema`.`COLUMNS`
  WHERE `TABLE_SCHEMA` = DATABASE()
    AND ((`TABLE_NAME` = 'project_contract'
          AND `COLUMN_NAME` IN ('id', 'contract_no', 'attachment_urls', 'status', 'custom_data',
                                'remark', 'deleted', 'tenant_id'))
      OR (`TABLE_NAME` = 'project_process_handover_review'
          AND `COLUMN_NAME` IN ('id', 'project_id', 'previous_task_id', 'next_task_id', 'review_round',
                                'status', 'submitted_by', 'submitted_at', 'reviewer_user_id', 'reviewed_at',
                                'reject_reason', 'attachment_urls', 'remark', 'review_remark', 'deleted',
                                'tenant_id')));
  IF v_shape_count <> 24 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'REVISED_FLOW_SCHEMA_SHAPE_INVALID: domain tables';
  END IF;

  SELECT GROUP_CONCAT(`COLUMN_NAME` ORDER BY `SEQ_IN_INDEX` SEPARATOR ',') INTO v_index_columns
  FROM `information_schema`.`STATISTICS`
  WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_base'
    AND `INDEX_NAME` = 'idx_project_acceptance_status';
  IF COALESCE(v_index_columns, '') <> 'acceptance_status,tenant_id' THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'REVISED_FLOW_SCHEMA_SHAPE_INVALID: acceptance status index';
  END IF;

  SELECT GROUP_CONCAT(`COLUMN_NAME` ORDER BY `SEQ_IN_INDEX` SEPARATOR ',') INTO v_index_columns
  FROM `information_schema`.`STATISTICS`
  WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_base'
    AND `INDEX_NAME` = 'idx_project_contract';
  IF COALESCE(v_index_columns, '') <> 'contract_id,tenant_id' THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'REVISED_FLOW_SCHEMA_SHAPE_INVALID: contract index';
  END IF;

  SELECT GROUP_CONCAT(`COLUMN_NAME` ORDER BY `SEQ_IN_INDEX` SEPARATOR ',') INTO v_index_columns
  FROM `information_schema`.`STATISTICS`
  WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_acceptance_record'
    AND `INDEX_NAME` = 'idx_acceptance_source';
  IF COALESCE(v_index_columns, '') <> 'source_acceptance_id,tenant_id' THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'REVISED_FLOW_SCHEMA_SHAPE_INVALID: acceptance source index';
  END IF;

  SELECT GROUP_CONCAT(`COLUMN_NAME` ORDER BY `SEQ_IN_INDEX` SEPARATOR ',') INTO v_index_columns
  FROM `information_schema`.`STATISTICS`
  WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_acceptance_record'
    AND `INDEX_NAME` = 'idx_acceptance_rework';
  IF COALESCE(v_index_columns, '') <> 'rework_id,tenant_id' THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'REVISED_FLOW_SCHEMA_SHAPE_INVALID: acceptance rework index';
  END IF;

  SELECT GROUP_CONCAT(`COLUMN_NAME` ORDER BY `SEQ_IN_INDEX` SEPARATOR ',') INTO v_index_columns
  FROM `information_schema`.`STATISTICS`
  WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_product_inbound_item'
    AND `INDEX_NAME` = 'idx_product_inbound_item_acceptance';
  IF COALESCE(v_index_columns, '') <> 'acceptance_record_id,tenant_id' THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'REVISED_FLOW_SCHEMA_SHAPE_INVALID: inbound acceptance index';
  END IF;
END$$

DELIMITER ;
CALL `project_revised_flow_schema_20260713`();
DROP PROCEDURE IF EXISTS `project_revised_flow_schema_20260713`;

DROP PROCEDURE IF EXISTS `project_revised_flow_data_20260713`;
DELIMITER $$

CREATE PROCEDURE `project_revised_flow_data_20260713`()
BEGIN
  DECLARE v_migration_code VARCHAR(64) DEFAULT 'REVISED_FLOW_20260713';
  DECLARE v_failure_count BIGINT DEFAULT 0;
  DECLARE v_lock_acquired INT DEFAULT 0;
  DECLARE v_lock_release INT DEFAULT 0;
  DECLARE v_done INT DEFAULT 0;
  DECLARE v_project_id BIGINT;
  DECLARE v_tenant_id BIGINT;
  DECLARE v_inbound_id BIGINT;
  DECLARE v_item_id BIGINT;
  DECLARE v_item_qty DECIMAL(18,4);
  DECLARE v_candidate_count BIGINT DEFAULT 0;
  DECLARE v_covering_count BIGINT DEFAULT 0;
  DECLARE v_candidate_id BIGINT DEFAULT NULL;
  DECLARE v_item_row_count BIGINT DEFAULT 0;
  DECLARE v_decision_status VARCHAR(16);
  DECLARE v_decision_code VARCHAR(64);
  DECLARE v_index_columns VARCHAR(255);

  DECLARE inbound_cursor CURSOR FOR
    SELECT i.`tenant_id`, i.`inbound_id`, i.`id`
    FROM `project_product_inbound_item` i
    LEFT JOIN `project_product_inbound` h
      ON h.`id` = i.`inbound_id`
     AND h.`tenant_id` = i.`tenant_id`
     AND h.`deleted` = b'0'
    WHERE i.`acceptance_record_id` IS NULL
      AND i.`deleted` = b'0'
      AND NOT EXISTS (
        SELECT 1
        FROM `project_revised_flow_migration_result` mr
        WHERE mr.`migration_code` = 'REVISED_FLOW_20260713'
          AND mr.`source_table` = 'project_product_inbound_item.allocation'
          AND mr.`source_id` = i.`id`
      )
    ORDER BY COALESCE(h.`project_id`, 9223372036854775807), i.`inbound_id`, i.`id`;

  DECLARE CONTINUE HANDLER FOR NOT FOUND SET v_done = 1;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    ROLLBACK;
    IF v_lock_acquired = 1 THEN
      SELECT RELEASE_LOCK('project_revised_flow_20260713') INTO v_lock_release;
    END IF;
    RESIGNAL;
  END;

  SET v_lock_acquired = 1;

  DROP TEMPORARY TABLE IF EXISTS `tmp_revised_acceptance_classification`;
  CREATE TEMPORARY TABLE `tmp_revised_acceptance_classification` AS
  SELECT a.`id` AS `acceptance_id`,
         a.`project_id`,
         a.`tenant_id`,
         COUNT(DISTINCT r.`id`) AS `reference_count`,
         MIN(r.`id`) AS `rework_id`,
         MIN(r.`acceptance_id`) AS `source_acceptance_id`,
         CASE
           WHEN COUNT(DISTINCT r.`id`) = 0 THEN NULL
           WHEN COUNT(DISTINCT r.`id`) > 1 THEN 'REINSPECTION_SOURCE_AMBIGUOUS'
           WHEN MAX(CASE WHEN r.`tenant_id` <> a.`tenant_id`
                              OR r.`project_id` <> a.`project_id` THEN 1 ELSE 0 END) = 1
             THEN 'REINSPECTION_SOURCE_CROSS_PROJECT'
           WHEN MIN(r.`acceptance_id`) IS NULL OR COUNT(DISTINCT src.`id`) = 0
             THEN 'REINSPECTION_SOURCE_MISSING'
           WHEN MAX(CASE WHEN src.`tenant_id` <> a.`tenant_id`
                              OR src.`project_id` <> a.`project_id` THEN 1 ELSE 0 END) = 1
             THEN 'REINSPECTION_SOURCE_CROSS_PROJECT'
           ELSE NULL
         END AS `failure_code`,
         CASE
           WHEN COUNT(DISTINCT r.`id`) = 0 THEN 'initial'
           WHEN COUNT(DISTINCT r.`id`) = 1
            AND MAX(CASE WHEN r.`tenant_id` <> a.`tenant_id`
                              OR r.`project_id` <> a.`project_id` THEN 1 ELSE 0 END) = 0
            AND MIN(r.`acceptance_id`) IS NOT NULL
            AND COUNT(DISTINCT src.`id`) = 1
            AND MAX(CASE WHEN src.`tenant_id` <> a.`tenant_id`
                              OR src.`project_id` <> a.`project_id` THEN 1 ELSE 0 END) = 0
             THEN 'reinspection'
           ELSE NULL
         END AS `target_type`
  FROM `project_acceptance_record` a
  LEFT JOIN `project_rework_record` r
    ON r.`verify_acceptance_id` = a.`id`
   AND r.`deleted` = b'0'
  LEFT JOIN `project_acceptance_record` src
    ON src.`id` = r.`acceptance_id`
   AND src.`deleted` = b'0'
  GROUP BY a.`id`, a.`project_id`, a.`tenant_id`;

  ALTER TABLE `tmp_revised_acceptance_classification`
    ADD PRIMARY KEY (`acceptance_id`);

  SELECT COUNT(*) INTO v_failure_count
  FROM `tmp_revised_acceptance_classification`
  WHERE `failure_code` IS NOT NULL;

  START TRANSACTION;
  INSERT INTO `project_revised_flow_migration_result`
      (`migration_code`, `source_table`, `source_id`, `project_id`, `tenant_id`,
       `decision_status`, `decision_code`, `target_id`, `detail`)
  SELECT v_migration_code,
         'project_acceptance_record.classification',
         c.`acceptance_id`, c.`project_id`, c.`tenant_id`,
         CASE WHEN c.`failure_code` IS NULL THEN 'SUCCESS' ELSE 'FAILURE' END,
         COALESCE(c.`failure_code`, CASE WHEN c.`target_type` = 'initial'
                   THEN 'CLASSIFIED_INITIAL' ELSE 'CLASSIFIED_REINSPECTION' END),
         CASE WHEN c.`target_type` = 'reinspection' THEN c.`rework_id` ELSE NULL END,
         CONCAT('reference_count=', c.`reference_count`)
  FROM `tmp_revised_acceptance_classification` c
  ON DUPLICATE KEY UPDATE
    `project_id` = VALUES(`project_id`),
    `tenant_id` = VALUES(`tenant_id`),
    `decision_status` = VALUES(`decision_status`),
    `decision_code` = VALUES(`decision_code`),
    `target_id` = VALUES(`target_id`),
    `detail` = VALUES(`detail`),
    `update_time` = CURRENT_TIMESTAMP;
  COMMIT;

  IF v_failure_count > 0 THEN
    SELECT COUNT(*) AS `total_count`,
           COALESCE(SUM(`decision_status` = 'SUCCESS'), 0) AS `success_count`,
           COALESCE(SUM(`decision_status` = 'FAILURE'), 0) AS `failure_count`
    FROM `project_revised_flow_migration_result`
    WHERE `migration_code` = v_migration_code;
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'REVISED_FLOW_REINSPECTION_CLASSIFICATION_FAILED';
  END IF;

  START TRANSACTION;
  UPDATE `project_acceptance_record` a
  JOIN `tmp_revised_acceptance_classification` c
    ON c.`acceptance_id` = a.`id`
  SET a.`acceptance_type` = c.`target_type`,
      a.`source_acceptance_id` = CASE WHEN c.`target_type` = 'reinspection'
                                      THEN c.`source_acceptance_id` ELSE NULL END,
      a.`rework_id` = CASE WHEN c.`target_type` = 'reinspection'
                           THEN c.`rework_id` ELSE NULL END;
  COMMIT;

  IF EXISTS (
    SELECT 1 FROM `information_schema`.`COLUMNS`
    WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_acceptance_record'
      AND `COLUMN_NAME` = 'acceptance_type' AND `IS_NULLABLE` = 'YES'
  ) THEN
    ALTER TABLE `project_acceptance_record`
      MODIFY COLUMN `acceptance_type` VARCHAR(32) NOT NULL DEFAULT 'initial' COMMENT '验收类型';
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM `information_schema`.`STATISTICS`
    WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_acceptance_record'
      AND `INDEX_NAME` = 'idx_acceptance_project_type'
  ) THEN
    ALTER TABLE `project_acceptance_record`
      ADD KEY `idx_acceptance_project_type` (`project_id`, `acceptance_type`, `status`, `tenant_id`);
  END IF;

  SELECT GROUP_CONCAT(`COLUMN_NAME` ORDER BY `SEQ_IN_INDEX` SEPARATOR ',') INTO v_index_columns
  FROM `information_schema`.`STATISTICS`
  WHERE `TABLE_SCHEMA` = DATABASE() AND `TABLE_NAME` = 'project_acceptance_record'
    AND `INDEX_NAME` = 'idx_acceptance_project_type';
  IF COALESCE(v_index_columns, '') <> 'project_id,acceptance_type,status,tenant_id' THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'REVISED_FLOW_SCHEMA_SHAPE_INVALID: acceptance type index';
  END IF;

  -- Legacy batch_qty is valid only when qualified_qty + unqualified_qty is strictly positive.
  START TRANSACTION;
  UPDATE `project_acceptance_record`
  SET `batch_qty` = `qualified_qty` + `unqualified_qty`,
      `result` = CASE
        WHEN `qualified_qty` > 0 AND `unqualified_qty` > 0 THEN 'mixed'
        WHEN `qualified_qty` > 0 THEN 'qualified'
        ELSE 'unqualified'
      END,
      `status` = CASE
        WHEN `status` = 'voided' THEN `status`
        WHEN `qualified_qty` > 0 AND `unqualified_qty` > 0 THEN 'mixed'
        WHEN `qualified_qty` > 0 THEN 'qualified'
        ELSE 'unqualified'
      END
  WHERE `qualified_qty` IS NOT NULL
    AND `unqualified_qty` IS NOT NULL
    AND `qualified_qty` >= 0
    AND `unqualified_qty` >= 0
    AND (`qualified_qty` + `unqualified_qty`) > 0
    AND `qualified_qty` <= 99999999999999.9999 - `unqualified_qty`;

  UPDATE `project_acceptance_record`
  SET `batch_qty` = 0
  WHERE `qualified_qty` IS NULL
     OR `unqualified_qty` IS NULL
     OR `qualified_qty` < 0
     OR `unqualified_qty` < 0
     OR (`qualified_qty` + `unqualified_qty`) <= 0
     OR `qualified_qty` > 99999999999999.9999 - `unqualified_qty`;

  INSERT INTO `project_revised_flow_migration_result`
      (`migration_code`, `source_table`, `source_id`, `project_id`, `tenant_id`,
       `decision_status`, `decision_code`, `target_id`, `detail`)
  SELECT v_migration_code,
         'project_acceptance_record.quantity',
         a.`id`, a.`project_id`, a.`tenant_id`,
         CASE WHEN a.`qualified_qty` IS NOT NULL AND a.`unqualified_qty` IS NOT NULL
                    AND a.`qualified_qty` >= 0 AND a.`unqualified_qty` >= 0
                    AND (a.`qualified_qty` + a.`unqualified_qty`) > 0
                    AND a.`qualified_qty` <= 99999999999999.9999 - a.`unqualified_qty`
              THEN 'SUCCESS' ELSE 'FAILURE' END,
         CASE WHEN a.`qualified_qty` IS NOT NULL AND a.`unqualified_qty` IS NOT NULL
                    AND a.`qualified_qty` >= 0 AND a.`unqualified_qty` >= 0
                    AND (a.`qualified_qty` + a.`unqualified_qty`) > 0
                    AND a.`qualified_qty` > 99999999999999.9999 - a.`unqualified_qty`
              THEN 'ACCEPTANCE_QUANTITY_OUT_OF_RANGE'
              WHEN a.`qualified_qty` IS NOT NULL AND a.`unqualified_qty` IS NOT NULL
                    AND a.`qualified_qty` >= 0 AND a.`unqualified_qty` >= 0
                    AND (a.`qualified_qty` + a.`unqualified_qty`) > 0
                    AND a.`qualified_qty` <= 99999999999999.9999 - a.`unqualified_qty`
              THEN 'ACCEPTANCE_QUANTITY_BACKFILLED' ELSE 'INVALID_ACCEPTANCE_QUANTITY' END,
         NULL,
         CONCAT('qualified=', COALESCE(a.`qualified_qty`, 'NULL'),
                ',unqualified=', COALESCE(a.`unqualified_qty`, 'NULL'),
                ',batch=', a.`batch_qty`)
  FROM `project_acceptance_record` a
  ON DUPLICATE KEY UPDATE
    `project_id` = VALUES(`project_id`),
    `tenant_id` = VALUES(`tenant_id`),
    `decision_status` = VALUES(`decision_status`),
    `decision_code` = VALUES(`decision_code`),
    `target_id` = VALUES(`target_id`),
    `detail` = VALUES(`detail`),
    `update_time` = CURRENT_TIMESTAMP;

  DROP TEMPORARY TABLE IF EXISTS `tmp_revised_project_progress`;
  CREATE TEMPORARY TABLE `tmp_revised_project_progress` AS
  SELECT s.`project_id`, s.`tenant_id`, s.`product_qty`, s.`fact_count`,
         s.`effective_qualified`,
         CASE
           WHEN s.`product_qty` IS NULL OR s.`product_qty` <= 0
             THEN 'INVALID_PROJECT_QUANTITY'
           WHEN s.`effective_qualified` > s.`product_qty`
             THEN 'ACCEPTANCE_TOTAL_OVERFLOW'
           ELSE NULL
         END AS `failure_code`,
         CASE
           WHEN s.`product_qty` IS NULL OR s.`product_qty` <= 0 THEN NULL
           WHEN s.`effective_qualified` > s.`product_qty` THEN NULL
           WHEN s.`fact_count` = 0 THEN 'pending'
           WHEN s.`effective_qualified` = s.`product_qty` THEN 'completed'
           ELSE 'partial'
         END AS `target_status`
  FROM (
    SELECT p.`id` AS `project_id`, p.`tenant_id`, p.`product_qty`,
           COUNT(a.`id`) AS `fact_count`,
           COALESCE(SUM(CASE
             WHEN a.`qualified_qty` IS NOT NULL AND a.`unqualified_qty` IS NOT NULL
              AND a.`qualified_qty` >= 0 AND a.`unqualified_qty` >= 0
              AND (a.`qualified_qty` + a.`unqualified_qty`) > 0
              AND a.`qualified_qty` <= 99999999999999.9999 - a.`unqualified_qty`
               THEN a.`qualified_qty`
             ELSE 0
           END), 0) AS `effective_qualified`
    FROM `project_base` p
    LEFT JOIN `project_acceptance_record` a
      ON a.`project_id` = p.`id`
     AND a.`tenant_id` = p.`tenant_id`
     AND a.`deleted` = b'0'
     AND a.`status` <> 'voided'
    WHERE p.`deleted` = b'0'
    GROUP BY p.`id`, p.`tenant_id`, p.`product_qty`
  ) s;

  UPDATE `project_base` p
  JOIN `tmp_revised_project_progress` x
    ON x.`project_id` = p.`id`
   AND x.`tenant_id` = p.`tenant_id`
  SET p.`acceptance_status` = x.`target_status`
  WHERE x.`failure_code` IS NULL;

  INSERT INTO `project_revised_flow_migration_result`
      (`migration_code`, `source_table`, `source_id`, `project_id`, `tenant_id`,
       `decision_status`, `decision_code`, `target_id`, `detail`)
  SELECT v_migration_code,
         'project_base.acceptance_status',
         x.`project_id`, x.`project_id`, x.`tenant_id`,
         CASE WHEN x.`failure_code` IS NULL THEN 'SUCCESS' ELSE 'FAILURE' END,
         COALESCE(x.`failure_code`, CONCAT('ACCEPTANCE_PROGRESS_', UPPER(x.`target_status`))),
         NULL,
         CONCAT('facts=', x.`fact_count`, ',effective_qualified=', x.`effective_qualified`,
                ',product_qty=', COALESCE(x.`product_qty`, 'NULL'))
  FROM `tmp_revised_project_progress` x
  ON DUPLICATE KEY UPDATE
    `project_id` = VALUES(`project_id`),
    `tenant_id` = VALUES(`tenant_id`),
    `decision_status` = VALUES(`decision_status`),
    `decision_code` = VALUES(`decision_code`),
    `target_id` = VALUES(`target_id`),
    `detail` = VALUES(`detail`),
    `update_time` = CURRENT_TIMESTAMP;
  COMMIT;

  DROP TEMPORARY TABLE IF EXISTS `tmp_revised_acceptance_capacity`;
  CREATE TEMPORARY TABLE `tmp_revised_acceptance_capacity` (
    `acceptance_id` BIGINT NOT NULL,
    `project_id` BIGINT NOT NULL,
    `tenant_id` BIGINT NOT NULL,
    `remaining_qty` DECIMAL(28,4) NOT NULL,
    PRIMARY KEY (`acceptance_id`),
    KEY `idx_tmp_revised_capacity_project` (`project_id`, `tenant_id`, `acceptance_id`)
  ) ENGINE=InnoDB;

  START TRANSACTION;
  INSERT INTO `tmp_revised_acceptance_capacity`
      (`acceptance_id`, `project_id`, `tenant_id`, `remaining_qty`)
  SELECT a.`id`, a.`project_id`, a.`tenant_id`,
         a.`qualified_qty` - COALESCE(used.`used_qty`, 0)
  FROM `project_acceptance_record` a
  LEFT JOIN (
    SELECT li.`acceptance_record_id`, SUM(li.`qty`) AS `used_qty`
    FROM `project_product_inbound_item` li
    WHERE li.`acceptance_record_id` IS NOT NULL
      AND li.`deleted` = b'0'
    GROUP BY li.`acceptance_record_id`
  ) used ON used.`acceptance_record_id` = a.`id`
  WHERE a.`deleted` = b'0'
    AND a.`acceptance_type` IN ('initial', 'reinspection')
    AND a.`status` IN ('qualified', 'mixed')
    AND a.`batch_qty` > 0
    AND a.`qualified_qty` > 0;

  OPEN inbound_cursor;

  inbound_loop: LOOP
    FETCH inbound_cursor
      INTO v_tenant_id, v_inbound_id, v_item_id;
    IF v_done = 1 THEN
      LEAVE inbound_loop;
    END IF;

    SET v_candidate_count = 0;
    SET v_covering_count = 0;
    SET v_candidate_id = NULL;
    SET v_decision_status = 'FAILURE';
    SET v_decision_code = NULL;
    SET v_project_id = NULL;
    SET v_item_qty = NULL;

    SELECT COUNT(*), MAX(i.`qty`), MAX(h.`project_id`)
      INTO v_item_row_count, v_item_qty, v_project_id
    FROM `project_product_inbound_item` i
    LEFT JOIN `project_product_inbound` h
      ON h.`id` = i.`inbound_id`
     AND h.`tenant_id` = i.`tenant_id`
     AND h.`deleted` = b'0'
    WHERE i.`id` = v_item_id
      AND i.`tenant_id` = v_tenant_id
      AND i.`deleted` = b'0'
      AND i.`acceptance_record_id` IS NULL
    FOR UPDATE;

    IF v_item_row_count <> 1 THEN
      SET v_decision_code = 'INBOUND_SOURCE_CHANGED';
    ELSEIF v_project_id IS NULL THEN
      SET v_decision_code = 'INBOUND_HEADER_INVALID';
    ELSEIF v_item_qty IS NULL OR v_item_qty <= 0 THEN
      SET v_decision_code = 'INVALID_INBOUND_QUANTITY';
    ELSE
      -- A no-op ordered update acquires every candidate row lock in ascending acceptance ID order.
      UPDATE `project_acceptance_record` a
      SET a.`id` = a.`id`
      WHERE a.`project_id` = v_project_id
        AND a.`tenant_id` = v_tenant_id
        AND a.`deleted` = b'0'
        AND a.`acceptance_type` IN ('initial', 'reinspection')
        AND a.`status` IN ('qualified', 'mixed')
        AND a.`batch_qty` > 0
        AND a.`qualified_qty` > 0
      ORDER BY a.`id` ASC;

      SELECT COUNT(*),
             COALESCE(SUM(CASE WHEN c.`remaining_qty` >= v_item_qty THEN 1 ELSE 0 END), 0)
        INTO v_candidate_count, v_covering_count
      FROM `tmp_revised_acceptance_capacity` c
      WHERE c.`project_id` = v_project_id
        AND c.`tenant_id` = v_tenant_id;

      IF v_candidate_count = 0 THEN
        SET v_decision_code = 'NO_CANDIDATE';
      ELSEIF v_covering_count = 0 THEN
        SET v_decision_code = 'INSUFFICIENT_CAPACITY';
      ELSEIF v_covering_count > 1 THEN
        SET v_decision_code = 'MULTIPLE_CANDIDATES';
      ELSE
        SELECT MIN(c.`acceptance_id`) INTO v_candidate_id
        FROM `tmp_revised_acceptance_capacity` c
        WHERE c.`project_id` = v_project_id
          AND c.`tenant_id` = v_tenant_id
          AND c.`remaining_qty` >= v_item_qty;

        UPDATE `project_product_inbound_item`
        SET `acceptance_record_id` = v_candidate_id
        WHERE `id` = v_item_id
          AND `tenant_id` = v_tenant_id
          AND `acceptance_record_id` IS NULL;
        IF ROW_COUNT() = 1 THEN
          SET v_decision_status = 'SUCCESS';
          SET v_decision_code = 'INBOUND_ACCEPTANCE_LINKED';
          UPDATE `tmp_revised_acceptance_capacity`
          SET `remaining_qty` = `remaining_qty` - v_item_qty
          WHERE `acceptance_id` = v_candidate_id;
        ELSE
          SET v_candidate_id = NULL;
          SET v_decision_code = 'INBOUND_SOURCE_CHANGED';
        END IF;
      END IF;
    END IF;

    INSERT INTO `project_revised_flow_migration_result`
        (`migration_code`, `source_table`, `source_id`, `project_id`, `tenant_id`,
         `decision_status`, `decision_code`, `target_id`, `detail`)
    VALUES (v_migration_code, 'project_product_inbound_item.allocation', v_item_id,
            v_project_id, v_tenant_id, v_decision_status, v_decision_code, v_candidate_id,
            CONCAT('inbound_id=', v_inbound_id, ',qty=', COALESCE(v_item_qty, 'NULL')))
    ON DUPLICATE KEY UPDATE
      `project_id` = VALUES(`project_id`),
      `tenant_id` = VALUES(`tenant_id`),
      `decision_status` = VALUES(`decision_status`),
      `decision_code` = VALUES(`decision_code`),
      `target_id` = VALUES(`target_id`),
      `detail` = VALUES(`detail`),
      `update_time` = CURRENT_TIMESTAMP;
  END LOOP;

  CLOSE inbound_cursor;

  -- Existing installations already have these stable menu IDs. Activate the bounded
  -- PC pages only after every data validation/allocation step has succeeded. Keeping
  -- this update in the final transaction leaves legacy routes untouched on failure.
  UPDATE `system_menu`
  SET `component` = CASE `id`
        WHEN 7927 THEN 'project/process/handover/index'
        WHEN 7918 THEN 'project/quality/acceptance/index'
        WHEN 7906 THEN 'project/material/inbound/index'
        ELSE `component`
      END,
      `updater` = 'system',
      `update_time` = CURRENT_TIMESTAMP
  WHERE `id` IN (7927, 7918, 7906)
    AND `deleted` = b'0'
    AND COALESCE(`component`, '') <> CASE `id`
          WHEN 7927 THEN 'project/process/handover/index'
          WHEN 7918 THEN 'project/quality/acceptance/index'
          WHEN 7906 THEN 'project/material/inbound/index'
          ELSE COALESCE(`component`, '')
        END;

  COMMIT;

  SELECT COUNT(*) AS `total_count`,
         COALESCE(SUM(`decision_status` = 'SUCCESS'), 0) AS `success_count`,
         COALESCE(SUM(`decision_status` = 'FAILURE'), 0) AS `failure_count`
  FROM `project_revised_flow_migration_result`
  WHERE `migration_code` = v_migration_code;

  DROP TEMPORARY TABLE IF EXISTS `tmp_revised_project_progress`;
  DROP TEMPORARY TABLE IF EXISTS `tmp_revised_acceptance_classification`;
  DROP TEMPORARY TABLE IF EXISTS `tmp_revised_acceptance_capacity`;
  SELECT RELEASE_LOCK('project_revised_flow_20260713') INTO v_lock_release;
  SET v_lock_acquired = 0;
  IF COALESCE(v_lock_release, 0) <> 1 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'REVISED_FLOW_MIGRATION_LOCK_RELEASE_FAILED';
  END IF;
END$$

DELIMITER ;
CALL `project_revised_flow_data_20260713`();
DROP PROCEDURE IF EXISTS `project_revised_flow_data_20260713`;
