USE `ruoyi-vue-pro`;

-- Restore the pre-O12 shape after importing db/schema.sql.
DROP TABLE IF EXISTS `project_outsourcing_command_dedup`;
DROP TABLE IF EXISTS `project_outsourcing_reconciliation_cancel_snapshot`;
DROP TABLE IF EXISTS `project_outsourcing_reconciliation_loss`;
DROP TABLE IF EXISTS `project_outsourcing_reconciliation_charge`;
DROP TABLE IF EXISTS `project_outsourcing_reconciliation`;
DROP TABLE IF EXISTS `project_outsourcing_output_cost_allocation`;
DROP TABLE IF EXISTS `project_outsourcing_virtual_outflow_allocation`;
DROP TABLE IF EXISTS `project_outsourcing_receipt_consumption_mapping`;
DROP TABLE IF EXISTS `project_outsourcing_receipt_item`;
DROP TABLE IF EXISTS `project_outsourcing_receipt`;
DROP TABLE IF EXISTS `project_outsourcing_issue_item`;
DROP TABLE IF EXISTS `project_outsourcing_issue`;
DROP TABLE IF EXISTS `project_outsourcing_order_item`;
DROP TABLE IF EXISTS `project_outsourcing_order`;
DROP TABLE IF EXISTS `project_outsourcing_vendor`;

ALTER TABLE `project_stock_ledger`
  DROP INDEX `uk_stock_ledger_reverse_source`;

ALTER TABLE `project_cost_ledger`
  DROP INDEX `uk_cost_ledger_reverse_source`,
  DROP INDEX `uk_cost_ledger_idempotency`,
  DROP COLUMN `reverse_source_id`,
  DROP COLUMN `reverse_flag`,
  DROP COLUMN `idempotency_key`;

INSERT INTO `project_stock_ledger`
    (`id`, `material_id`, `project_id`, `biz_type`, `biz_no`, `biz_id`, `biz_item_id`,
     `direction`, `warehouse_code`, `change_qty`, `before_qty`, `after_qty`,
     `idempotency_key`, `reverse_flag`, `reverse_source_id`, `deleted`, `tenant_id`)
VALUES
    (98723001, 1, 1, 'LEGACY_OUT', 'O12-VALID-1', 98723001, 98723101,
     'OUT', 'default', -2.0000, 10.0000, 8.0000,
     'o12-valid-stock-1', 0, NULL, b'0', 723),
    (98723002, 1, 1, 'LEGACY_REVERSE', 'O12-VALID-2', 98723002, 98723102,
     'IN', 'default', 2.0000, 8.0000, 10.0000,
     'o12-valid-stock-2', 1, 98723001, b'0', 723),
    (98723003, 2, 1, 'LEGACY_OUT', 'O12-VALID-3', 98723003, 98723103,
     'OUT', 'default', -1.0000, 5.0000, 4.0000,
     'o12-valid-stock-3', 0, NULL, b'0', 723);

INSERT INTO `project_cost_ledger`
    (`id`, `project_id`, `source_type`, `source_id`, `cost_type`, `amount`,
     `occur_date`, `remark`, `deleted`, `tenant_id`)
VALUES
    (98723201, 1, 'LEGACY', 98723201, 'MATERIAL', 25.50,
     '2026-07-22', 'O12 valid legacy cost row', b'0', 723);
