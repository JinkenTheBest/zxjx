-- MAT-007-E: acceptance application layer. Safe to run repeatedly on an existing database.
USE `ruoyi-vue-pro`;

CREATE TABLE IF NOT EXISTS `project_acceptance_application` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '验收申请 ID',
  `request_id` VARCHAR(100) NULL COMMENT '申请幂等请求号',
  `acceptance_no` VARCHAR(64) NOT NULL COMMENT '系统验收单号',
  `round_no` INT NOT NULL DEFAULT 1 COMMENT '验收轮次',
  `project_id` BIGINT NOT NULL COMMENT '项目 ID',
  `process_task_id` BIGINT NOT NULL COMMENT '末道工序 ID',
  `acceptance_type` VARCHAR(32) NOT NULL DEFAULT 'initial' COMMENT '验收类型',
  `source_acceptance_id` BIGINT NULL COMMENT '复验来源验收记录 ID',
  `rework_id` BIGINT NULL COMMENT '关联返修记录 ID',
  `acceptance_record_id` BIGINT NULL COMMENT '处理后验收记录 ID',
  `applicant_user_id` BIGINT NOT NULL COMMENT '申请人',
  `apply_time` DATETIME NOT NULL COMMENT '申请时间',
  `inspector_user_id` BIGINT NULL COMMENT '验收人',
  `inspect_time` DATETIME NULL COMMENT '验收时间',
  `status` VARCHAR(50) NOT NULL DEFAULT 'draft' COMMENT '申请状态',
  `result` VARCHAR(50) NULL COMMENT '验收结果',
  `batch_qty` DECIMAL(18,4) NOT NULL DEFAULT 0 COMMENT '申请/验收数量',
  `qualified_qty` DECIMAL(18,4) NOT NULL DEFAULT 0 COMMENT '合格数量',
  `unqualified_qty` DECIMAL(18,4) NOT NULL DEFAULT 0 COMMENT '不合格数量',
  `problem_desc` VARCHAR(1000) NULL COMMENT '问题描述',
  `full_rework` BIT(1) NOT NULL DEFAULT b'0' COMMENT '是否整单返修',
  `attachment_urls` JSON NULL COMMENT '附件 URL 列表',
  `custom_data` JSON NULL COMMENT '扩展字段',
  `remark` VARCHAR(500) NULL COMMENT '备注',
  `creator` VARCHAR(64) NULL DEFAULT '',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` VARCHAR(64) NULL DEFAULT '',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` BIT(1) NOT NULL DEFAULT b'0',
  `tenant_id` BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_acceptance_application_no` (`acceptance_no`, `tenant_id`),
  UNIQUE KEY `uk_acceptance_application_request` (`tenant_id`, `applicant_user_id`, `request_id`),
  KEY `idx_acceptance_application_project` (`project_id`, `tenant_id`),
  KEY `idx_acceptance_application_task` (`process_task_id`, `tenant_id`),
  KEY `idx_acceptance_application_status` (`status`, `tenant_id`),
  KEY `idx_acceptance_application_source` (`source_acceptance_id`, `tenant_id`),
  KEY `idx_acceptance_application_rework` (`rework_id`, `tenant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='项目验收申请';

-- The application layer must be deployable on an existing database without seed.sql.
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`,
                           `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`,
                           `creator`, `updater`, `deleted`)
VALUES
    (7946, '验收申请', 'project:acceptance-application:query', 2, 64, 7800, 'acceptance-application',
     'ep:checked', 'project/quality/acceptanceApplication/index', 'ProjectAcceptanceApplication', 0, b'1', b'1', b'1', 'system', 'system', b'0'),
    (7947, '验收申请新增', 'project:acceptance-application:create', 3, 10, 7946, '', '',
     NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
    (7948, '验收申请提交处理', 'project:acceptance-application:update', 3, 20, 7946, '', '',
     NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0')
ON DUPLICATE KEY UPDATE
    `name` = VALUES(`name`), `permission` = VALUES(`permission`), `type` = VALUES(`type`),
    `sort` = VALUES(`sort`), `parent_id` = VALUES(`parent_id`), `path` = VALUES(`path`),
    `icon` = VALUES(`icon`), `component` = VALUES(`component`), `component_name` = VALUES(`component_name`),
    `status` = VALUES(`status`), `visible` = VALUES(`visible`), `keep_alive` = VALUES(`keep_alive`),
    `always_show` = VALUES(`always_show`), `updater` = 'system', `update_time` = CURRENT_TIMESTAMP,
    `deleted` = b'0';

UPDATE `system_role_menu` rm
JOIN `system_role` r ON r.`id` = rm.`role_id` AND r.`tenant_id` = rm.`tenant_id`
JOIN `system_menu` m ON m.`id` = rm.`menu_id`
SET rm.`deleted` = b'0', rm.`updater` = 'system', rm.`update_time` = CURRENT_TIMESTAMP
WHERE rm.`deleted` = b'1'
  AND r.`deleted` = b'0'
  AND m.`deleted` = b'0'
  AND r.`code` IN ('project_leader', 'project_prod_admin', 'project_dispatcher',
                   'project_workshop_manager', 'project_workshop_stat', 'tenant_admin')
  AND m.`permission` IN (
      'project:acceptance-application:query',
      'project:acceptance-application:create',
      'project:acceptance-application:update'
  );

INSERT INTO `system_role_menu` (`role_id`, `menu_id`, `creator`, `updater`, `deleted`, `tenant_id`)
SELECT r.`id`, m.`id`, 'system', 'system', b'0', r.`tenant_id`
FROM `system_role` r
JOIN `system_menu` m ON m.`permission` IN (
    'project:acceptance-application:query',
    'project:acceptance-application:create',
    'project:acceptance-application:update'
) AND m.`deleted` = b'0'
WHERE r.`deleted` = b'0'
  AND r.`code` IN ('project_leader', 'project_prod_admin', 'project_dispatcher',
        'project_workshop_manager', 'project_workshop_stat', 'tenant_admin')
  AND NOT EXISTS (
      SELECT 1 FROM `system_role_menu` rm
      WHERE rm.`role_id` = r.`id` AND rm.`menu_id` = m.`id` AND rm.`tenant_id` = r.`tenant_id`
  );
