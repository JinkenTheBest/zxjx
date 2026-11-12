-- PH2-082: optional contract customer; no historical customer inference or data updates.
ALTER TABLE `project_contract`
  ADD COLUMN `customer_id` BIGINT NULL COMMENT '客户编号（选填）' AFTER `contract_no`,
  ADD INDEX `idx_contract_customer` (`tenant_id`, `customer_id`, `deleted`, `id`);
