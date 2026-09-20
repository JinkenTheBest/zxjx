-- Restore attachment permissions for the tenant-scoped project roles.
-- The operation is idempotent and also restores soft-deleted role-menu rows.
INSERT INTO system_role_menu (role_id, menu_id, creator, updater, deleted, tenant_id)
SELECT r.id, m.id, 'system', 'system', b'0', r.tenant_id
FROM system_role r
JOIN system_menu m
  ON m.permission = 'project:attachment:query'
WHERE r.deleted = b'0'
  AND r.code IN (
       'tenant_admin',
       'project_leader',
       'project_prod_admin',
       'project_dispatcher',
       'project_workshop_manager',
       'project_workshop_stat',
       'project_worker',
       'project_purchase',
       'project_finance'
     )
  AND m.deleted = b'0'
  AND NOT EXISTS (
      SELECT 1
      FROM system_role_menu existing_rm
      WHERE existing_rm.role_id = r.id
        AND existing_rm.menu_id = m.id
        AND existing_rm.tenant_id = r.tenant_id
  );

INSERT INTO system_role_menu (role_id, menu_id, creator, updater, deleted, tenant_id)
SELECT r.id, m.id, 'system', 'system', b'0', r.tenant_id
FROM system_role r
JOIN system_menu m
  ON m.permission IN ('project:attachment:create', 'project:attachment:delete')
WHERE r.deleted = b'0'
  AND r.code IN (
       'tenant_admin',
       'project_leader',
       'project_prod_admin',
       'project_dispatcher',
       'project_purchase'
     )
  AND m.deleted = b'0'
  AND NOT EXISTS (
      SELECT 1
      FROM system_role_menu existing_rm
      WHERE existing_rm.role_id = r.id
        AND existing_rm.menu_id = m.id
        AND existing_rm.tenant_id = r.tenant_id
  );

UPDATE system_role_menu rm
JOIN system_role r
  ON r.id = rm.role_id
 AND r.tenant_id = rm.tenant_id
JOIN system_menu m ON m.id = rm.menu_id
SET rm.deleted = b'0',
    rm.updater = 'system',
    rm.update_time = CURRENT_TIMESTAMP
WHERE r.deleted = b'0'
  AND r.code IN (
       'tenant_admin',
       'project_leader',
       'project_prod_admin',
       'project_dispatcher',
       'project_workshop_manager',
       'project_workshop_stat',
       'project_worker',
       'project_purchase',
       'project_finance'
     )
  AND m.deleted = b'0'
  AND m.permission = 'project:attachment:query'
  AND rm.tenant_id = r.tenant_id;

UPDATE system_role_menu rm
JOIN system_role r
  ON r.id = rm.role_id
 AND r.tenant_id = rm.tenant_id
JOIN system_menu m ON m.id = rm.menu_id
SET rm.deleted = b'0',
    rm.updater = 'system',
    rm.update_time = CURRENT_TIMESTAMP
WHERE r.deleted = b'0'
  AND r.code IN (
       'tenant_admin',
       'project_leader',
       'project_prod_admin',
       'project_dispatcher',
       'project_purchase'
     )
  AND m.deleted = b'0'
  AND m.permission IN ('project:attachment:create', 'project:attachment:delete')
  AND rm.tenant_id = r.tenant_id;
