-- MAT-176: new purchase plan details; no existing data is changed.
CREATE TABLE IF NOT EXISTS `project_plan_purchase_item` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `plan_approval_id` bigint NOT NULL,
  `material_id` bigint NOT NULL,
  `material_name` varchar(255) DEFAULT NULL,
  `unit` varchar(50) DEFAULT NULL,
  `qty` decimal(18,4) NOT NULL,
  `unit_price` decimal(18,2) NOT NULL,
  `tenant_id` bigint NOT NULL DEFAULT 0,
  `deleted` bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (`id`),
  KEY `idx_plan_tenant` (`tenant_id`,`plan_approval_id`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='采购计划物料明细';

-- MAT-176/B 采购入库独立表；增量创建，不修改既有业务记录。
CREATE TABLE IF NOT EXISTS `project_purchase_inbound` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `inbound_no` varchar(100) NOT NULL,
  `project_id` bigint NOT NULL,
  `plan_approval_id` bigint NOT NULL,
  `plan_no` varchar(100) NOT NULL,
  `inbound_date` date NOT NULL,
  `total_qty` decimal(18,4) NOT NULL,
  `status` varchar(32) NOT NULL DEFAULT 'draft',
  `confirm_user_id` bigint DEFAULT NULL,
  `confirm_time` datetime DEFAULT NULL,
  `reverse_user_id` bigint DEFAULT NULL,
  `reverse_time` datetime DEFAULT NULL,
  `reverse_reason` varchar(500) DEFAULT NULL,
  `remark` varchar(500) DEFAULT NULL,
  `creator` varchar(64) DEFAULT '',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` bit(1) NOT NULL DEFAULT b'0',
  `tenant_id` bigint NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_tenant_inbound_no` (`tenant_id`,`inbound_no`),
  KEY `idx_tenant_plan_status` (`tenant_id`,`plan_approval_id`,`status`),
  KEY `idx_tenant_project` (`tenant_id`,`project_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='采购入库单';

CREATE TABLE IF NOT EXISTS `project_purchase_inbound_item` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `inbound_id` bigint NOT NULL,
  `plan_item_id` bigint NOT NULL,
  `material_id` bigint NOT NULL,
  `material_name` varchar(255) NOT NULL,
  `unit` varchar(64) DEFAULT NULL,
  `qty` decimal(18,4) NOT NULL,
  `unit_price` decimal(18,2) NOT NULL,
  `amount` decimal(18,2) NOT NULL,
  `creator` varchar(64) DEFAULT '',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` varchar(64) DEFAULT '',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` bit(1) NOT NULL DEFAULT b'0',
  `tenant_id` bigint NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_tenant_inbound` (`tenant_id`,`inbound_id`),
  KEY `idx_tenant_plan_item` (`tenant_id`,`plan_item_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='采购入库明细';
