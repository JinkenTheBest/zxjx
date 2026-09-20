USE `ruoyi-vue-pro`;

-- Independent pre-revised shape for fail-loud reinspection classification.
DROP TABLE IF EXISTS `project_revised_flow_migration_result`;
DROP TABLE IF EXISTS `project_process_handover_review`;
DROP TABLE IF EXISTS `project_contract`;

ALTER TABLE `project_base`
  DROP INDEX `idx_project_acceptance_status`,
  DROP INDEX `idx_project_contract`,
  DROP COLUMN `acceptance_status`,
  DROP COLUMN `contract_id`;

ALTER TABLE `project_acceptance_record`
  DROP INDEX `idx_acceptance_project_type`,
  DROP INDEX `idx_acceptance_source`,
  DROP INDEX `idx_acceptance_rework`,
  DROP COLUMN `batch_qty`,
  DROP COLUMN `acceptance_type`,
  DROP COLUMN `source_acceptance_id`,
  DROP COLUMN `rework_id`;

ALTER TABLE `project_product_inbound_item`
  DROP INDEX `idx_product_inbound_item_acceptance`,
  DROP COLUMN `acceptance_record_id`;

-- Existing installations may still point at the pre-revision PC components. A failed
-- data migration must leave these routes unchanged instead of exposing incompatible pages.
INSERT INTO `system_menu`
    (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`,
     `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `updater`, `deleted`)
VALUES
    (7927, 'Legacy handover', 'project:process-handover:query', 2, 61, 7800,
     'process-handover', '', 'project/processHandover/index', 'ProjectProcessHandover',
     0, b'1', b'1', b'1', 'system', 'system', b'0'),
    (7918, 'Legacy acceptance', 'project:acceptance-record:query', 2, 63, 7800,
     'acceptance-record', '', 'project/acceptanceRecord/index', 'ProjectAcceptanceRecord',
     0, b'1', b'1', b'1', 'system', 'system', b'0'),
    (7906, 'Legacy inbound', 'project:product-inbound:query', 2, 68, 7800,
     'product-inbound', '', 'project/productInbound/index', 'ProjectProductInbound',
     0, b'1', b'1', b'1', 'system', 'system', b'0')
ON DUPLICATE KEY UPDATE
  `component` = VALUES(`component`),
  `updater` = VALUES(`updater`),
  `update_time` = CURRENT_TIMESTAMP,
  `deleted` = b'0';

INSERT INTO `project_base`
    (`id`, `project_code`, `project_name`, `product_qty`, `status`, `deleted`, `tenant_id`)
VALUES
    (91101, 'MIG-INVALID-AMBIGUOUS', '歧义复验来源', 10, 'legacy', b'0', 1),
    (91102, 'MIG-INVALID-CROSS', '跨订单复验来源', 10, 'legacy', b'0', 1),
    (91103, 'MIG-INVALID-MISSING', '缺失复验来源', 10, 'legacy', b'0', 1);

INSERT INTO `project_acceptance_record`
    (`id`, `acceptance_no`, `project_id`, `status`, `result`, `qualified_qty`,
     `unqualified_qty`, `deleted`, `tenant_id`)
VALUES
    (95101, 'MIG-I-95101', 91101, 'legacy_pending', 'legacy_result', 1, 0, b'0', 1),
    (95111, 'MIG-I-95111', 91101, 'legacy_pending', 'legacy_result', 1, 0, b'0', 1),
    (95112, 'MIG-I-95112', 91101, 'legacy_pending', 'legacy_result', 1, 0, b'0', 1),
    (95201, 'MIG-I-95201', 91102, 'legacy_pending', 'legacy_result', 1, 0, b'0', 1),
    (95211, 'MIG-I-95211', 91103, 'legacy_pending', 'legacy_result', 1, 0, b'0', 1),
    (95301, 'MIG-I-95301', 91103, 'legacy_pending', 'legacy_result', 1, 0, b'0', 1);

INSERT INTO `project_rework_record`
    (`id`, `rework_no`, `project_id`, `acceptance_id`, `round_no`, `status`,
     `verify_acceptance_id`, `deleted`, `tenant_id`)
VALUES
    (96101, 'MIG-I-R-96101', 91101, 95111, 1, 'completed', 95101, b'0', 1),
    (96102, 'MIG-I-R-96102', 91102, 95112, 2, 'completed', 95101, b'0', 1),
    (96201, 'MIG-I-R-96201', 91102, 95211, 1, 'completed', 95201, b'0', 1),
    (96301, 'MIG-I-R-96301', 91103, 999999, 1, 'completed', 95301, b'0', 1);
