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

-- Two rows in the same tenant reverse the same source; migration must fail before DDL.
INSERT INTO `project_stock_ledger`
    (`id`, `material_id`, `project_id`, `biz_type`, `biz_no`, `biz_id`, `biz_item_id`,
     `direction`, `warehouse_code`, `change_qty`, `before_qty`, `after_qty`,
     `idempotency_key`, `reverse_flag`, `reverse_source_id`, `deleted`, `tenant_id`)
VALUES
    (98724001, 1, 1, 'LEGACY_OUT', 'O12-INVALID-SOURCE', 98724001, 98724101,
     'OUT', 'default', -2.0000, 10.0000, 8.0000,
     'o12-invalid-stock-source', 0, NULL, b'0', 724),
    (98724002, 1, 1, 'LEGACY_REVERSE', 'O12-INVALID-R1', 98724002, 98724102,
     'IN', 'default', 2.0000, 8.0000, 10.0000,
     'o12-invalid-stock-r1', 1, 98724001, b'0', 724),
    (98724003, 1, 1, 'LEGACY_REVERSE', 'O12-INVALID-R2', 98724003, 98724103,
     'IN', 'default', 2.0000, 8.0000, 10.0000,
     'o12-invalid-stock-r2', 1, 98724001, b'0', 724);

INSERT INTO `project_cost_ledger`
    (`id`, `project_id`, `source_type`, `source_id`, `cost_type`, `amount`,
     `occur_date`, `remark`, `deleted`, `tenant_id`)
VALUES
    (98724201, 1, 'LEGACY', 98724201, 'MATERIAL', 25.50,
     '2026-07-22', 'O12 invalid legacy cost row', b'0', 724);
