-- Add the tenant-scoped Qwen credential query/update permissions.
-- This migration never stores, reads, or logs credential material.

INSERT INTO `system_menu` (`name`, `permission`, `type`, `sort`, `parent_id`,
                           `path`, `icon`, `component`, `component_name`, `status`,
                           `visible`, `keep_alive`, `always_show`, `creator`, `updater`, `deleted`)
SELECT x.`name`, x.`permission`, 3, x.`sort`, 7840, '', '', NULL, NULL, 0,
       b'1', b'1', b'1', 'system', 'system', b'0'
FROM (
  SELECT 'Qwen credential query' AS `name`, 'project:ai-credential:query' AS `permission`, 70 AS `sort`
  UNION ALL SELECT 'Qwen credential update', 'project:ai-credential:update', 80
) x
WHERE NOT EXISTS (
  SELECT 1 FROM `system_menu` m WHERE m.`permission` = x.`permission`
);

UPDATE `system_menu` m
JOIN (
  SELECT 'Qwen credential query' AS `name`, 'project:ai-credential:query' AS `permission`, 70 AS `sort`
  UNION ALL SELECT 'Qwen credential update', 'project:ai-credential:update', 80
) x ON x.`permission` = m.`permission`
SET m.`name` = x.`name`, m.`type` = 3, m.`sort` = x.`sort`, m.`parent_id` = 7840,
    m.`status` = 0, m.`visible` = b'1', m.`keep_alive` = b'1', m.`always_show` = b'1',
    m.`updater` = 'system', m.`update_time` = CURRENT_TIMESTAMP, m.`deleted` = b'0';

INSERT INTO `system_role_menu` (`role_id`, `menu_id`, `creator`, `updater`, `deleted`, `tenant_id`)
SELECT r.`id`, m.`id`, 'system', 'system', b'0', r.`tenant_id`
FROM `system_role` r
JOIN `system_menu` m ON m.`permission` IN (
    'project:ai-credential:query', 'project:ai-credential:update')
WHERE r.`deleted` = b'0'
  AND r.`code` IN ('project_leader', 'project_prod_admin')
  AND m.`deleted` = b'0'
  AND NOT EXISTS (
    SELECT 1 FROM `system_role_menu` rm
    WHERE rm.`role_id` = r.`id` AND rm.`menu_id` = m.`id` AND rm.`tenant_id` = r.`tenant_id`
  );

UPDATE `system_role_menu` rm
JOIN `system_role` r ON r.`id` = rm.`role_id` AND r.`tenant_id` = rm.`tenant_id`
JOIN `system_menu` m ON m.`id` = rm.`menu_id`
SET rm.`deleted` = b'0', rm.`updater` = 'system', rm.`update_time` = CURRENT_TIMESTAMP
WHERE r.`deleted` = b'0' AND r.`code` IN ('project_leader', 'project_prod_admin')
  AND m.`permission` IN ('project:ai-credential:query', 'project:ai-credential:update');
