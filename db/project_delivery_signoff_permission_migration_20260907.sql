-- MAT-075: shared package 111 and all its tenant administrators, approved by user.
-- Run on the host MySQL with no --force; any error closes the connection and rolls back.
USE `ruoyi-vue-pro`;
SET NAMES utf8mb4;
START TRANSACTION;

INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         status, visible, keep_alive, always_show, creator, updater, deleted)
SELECT 7999, '交付签收修改（确认/取消）', 'project:delivery-signoff:update', 3, 20, 7922, '', '',
       0, b'1', b'1', b'1', 'MAT-075', 'MAT-075', b'0'
WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission = 'project:delivery-signoff:update');

SET @signoff_menu_id = (SELECT id FROM system_menu
    WHERE permission = 'project:delivery-signoff:update' AND deleted = b'0' AND status = 0);

UPDATE system_tenant_package
SET menu_ids = JSON_ARRAY_APPEND(menu_ids, '$', CAST(@signoff_menu_id AS UNSIGNED)),
    updater = 'MAT-075', update_time = CURRENT_TIMESTAMP
WHERE id = 111 AND deleted = b'0' AND @signoff_menu_id IS NOT NULL
  AND NOT JSON_CONTAINS(menu_ids, CAST(@signoff_menu_id AS JSON));
SELECT ROW_COUNT() AS packages_updated;

INSERT INTO system_role_menu (role_id, menu_id, creator, updater, deleted, tenant_id)
SELECT r.id, @signoff_menu_id, 'MAT-075', 'MAT-075', b'0', r.tenant_id
FROM system_role r
JOIN system_tenant t ON t.id = r.tenant_id AND t.deleted = b'0' AND t.package_id = 111
WHERE r.code = 'tenant_admin' AND r.deleted = b'0' AND @signoff_menu_id IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM system_role_menu rm
      WHERE rm.role_id = r.id AND rm.menu_id = @signoff_menu_id AND rm.deleted = b'0');
SELECT ROW_COUNT() AS administrator_grants_added;

COMMIT;
SELECT @signoff_menu_id AS signoff_menu_id;
