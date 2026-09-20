-- Restore the mobile work-report create permission on existing installations.
-- The operation is safe to replay and keeps the permission available to the
-- same production roles that can query work reports.

INSERT INTO `system_menu` (`name`, `permission`, `type`, `sort`, `parent_id`,
                           `path`, `icon`, `component`, `component_name`, `status`,
                           `visible`, `keep_alive`, `always_show`, `creator`, `updater`, `deleted`)
SELECT 'Project work report create', 'project:work-report:create', 3, 10, 7901,
       '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'
WHERE NOT EXISTS (
    SELECT 1
    FROM `system_menu`
    WHERE `permission` = 'project:work-report:create'
);

UPDATE `system_menu`
SET `name` = 'Project work report create',
    `type` = 3,
    `sort` = 10,
    `parent_id` = 7901,
    `path` = '',
    `icon` = '',
    `component` = NULL,
    `component_name` = NULL,
    `status` = 0,
    `visible` = b'1',
    `keep_alive` = b'1',
    `always_show` = b'1',
    `updater` = 'system',
    `update_time` = CURRENT_TIMESTAMP,
    `deleted` = b'0'
WHERE `permission` = 'project:work-report:create';

INSERT INTO `system_role_menu` (`role_id`, `menu_id`, `creator`, `updater`, `deleted`, `tenant_id`)
SELECT r.`id`, m.`id`, 'system', 'system', b'0', r.`tenant_id`
FROM `system_role` r
JOIN `system_menu` m
  ON m.`permission` = 'project:work-report:create'
 AND m.`deleted` = b'0'
WHERE r.`deleted` = b'0'
  AND r.`code` IN ('project_leader', 'project_prod_admin', 'project_dispatcher',
                   'project_workshop_manager', 'project_workshop_stat', 'tenant_admin')
  AND NOT EXISTS (
      SELECT 1
      FROM `system_role_menu` rm
      WHERE rm.`role_id` = r.`id`
        AND rm.`menu_id` = m.`id`
        AND rm.`tenant_id` = r.`tenant_id`
  );

UPDATE `system_role_menu` rm
JOIN `system_role` r
  ON r.`id` = rm.`role_id`
 AND r.`tenant_id` = rm.`tenant_id`
JOIN `system_menu` m
  ON m.`id` = rm.`menu_id`
SET rm.`deleted` = b'0',
    rm.`updater` = 'system',
    rm.`update_time` = CURRENT_TIMESTAMP
WHERE r.`deleted` = b'0'
  AND r.`code` IN ('project_leader', 'project_prod_admin', 'project_dispatcher',
                   'project_workshop_manager', 'project_workshop_stat', 'tenant_admin')
  AND m.`permission` = 'project:work-report:create';

-- Add the PC update permission to the same idempotent migration so existing
-- installations can reach the backend update endpoint without changing the
-- role set used by work-report creation.
INSERT INTO `system_menu` (`name`, `permission`, `type`, `sort`, `parent_id`,
                           `path`, `icon`, `component`, `component_name`, `status`,
                           `visible`, `keep_alive`, `always_show`, `creator`, `updater`, `deleted`)
SELECT 'Project work report update', 'project:work-report:update', 3, 20, 7901,
       '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'
WHERE NOT EXISTS (
    SELECT 1
    FROM `system_menu`
    WHERE `permission` = 'project:work-report:update'
);

UPDATE `system_menu`
SET `name` = 'Project work report update',
    `type` = 3,
    `sort` = 20,
    `parent_id` = 7901,
    `path` = '',
    `icon` = '',
    `component` = NULL,
    `component_name` = NULL,
    `status` = 0,
    `visible` = b'1',
    `keep_alive` = b'1',
    `always_show` = b'1',
    `updater` = 'system',
    `update_time` = CURRENT_TIMESTAMP,
    `deleted` = b'0'
WHERE `permission` = 'project:work-report:update';

INSERT INTO `system_role_menu` (`role_id`, `menu_id`, `creator`, `updater`, `deleted`, `tenant_id`)
SELECT r.`id`, m.`id`, 'system', 'system', b'0', r.`tenant_id`
FROM `system_role` r
JOIN `system_menu` m
  ON m.`permission` = 'project:work-report:update'
 AND m.`deleted` = b'0'
WHERE r.`deleted` = b'0'
  AND r.`code` IN ('project_leader', 'project_prod_admin', 'project_dispatcher',
                   'project_workshop_manager', 'project_workshop_stat', 'tenant_admin')
  AND NOT EXISTS (
      SELECT 1
      FROM `system_role_menu` rm
      WHERE rm.`role_id` = r.`id`
        AND rm.`menu_id` = m.`id`
        AND rm.`tenant_id` = r.`tenant_id`
  );

UPDATE `system_role_menu` rm
JOIN `system_role` r
  ON r.`id` = rm.`role_id`
 AND r.`tenant_id` = rm.`tenant_id`
JOIN `system_menu` m
  ON m.`id` = rm.`menu_id`
SET rm.`deleted` = b'0',
    rm.`updater` = 'system',
    rm.`update_time` = CURRENT_TIMESTAMP
WHERE r.`deleted` = b'0'
  AND r.`code` IN ('project_leader', 'project_prod_admin', 'project_dispatcher',
                   'project_workshop_manager', 'project_workshop_stat', 'tenant_admin')
  AND m.`permission` = 'project:work-report:update';
