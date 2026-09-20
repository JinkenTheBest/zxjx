USE `ruoyi-vue-pro`;

-- Isolated HTTP/Flowable verification accounts. All reuse the known admin123 test hash.
INSERT INTO system_users
  (id, username, password, nickname, remark, dept_id, post_ids, email, mobile, sex, avatar,
   status, login_ip, login_date, creator, updater, deleted, tenant_id)
SELECT x.user_id, x.username, admin.password, x.nickname, 'BPM flow verification only', 103, NULL,
       CONCAT(x.username, '@example.invalid'), x.mobile, 0, '', 0, '', NULL, 'system', 'system', b'0', 1
FROM (
  SELECT 910001 AS user_id, 'bpmleader' AS username, 'BPM部门负责人' AS nickname, '19100000001' AS mobile
  UNION ALL SELECT 910002, 'bpmprod', 'BPM生产审批', '19100000002'
  UNION ALL SELECT 910003, 'bpmpurchase', 'BPM采购审批', '19100000003'
  UNION ALL SELECT 910004, 'bpmfinance', 'BPM财务审批', '19100000004'
) x
JOIN system_users admin ON admin.id = 1 AND admin.tenant_id = 1
WHERE NOT EXISTS (
  SELECT 1 FROM system_users existing
  WHERE existing.id = x.user_id OR (existing.username = x.username AND existing.tenant_id = 1)
);

INSERT INTO system_user_role (user_id, role_id, creator, updater, deleted, tenant_id)
SELECT assignment.user_id, role.id, 'system', 'system', b'0', 1
FROM (
  SELECT 910001 AS user_id, 'project_leader' AS role_code
  UNION ALL SELECT 910002, 'project_prod_admin'
  UNION ALL SELECT 910003, 'project_purchase'
  UNION ALL SELECT 910004, 'project_finance'
) assignment
JOIN system_role role ON role.code = assignment.role_code AND role.tenant_id = 1 AND role.deleted = b'0'
WHERE NOT EXISTS (
  SELECT 1 FROM system_user_role existing
  WHERE existing.user_id = assignment.user_id
    AND existing.role_id = role.id
    AND existing.tenant_id = 1
);

UPDATE system_dept
SET leader_user_id = 910001, updater = 'system', update_time = CURRENT_TIMESTAMP
WHERE id = 103 AND tenant_id = 1;

INSERT INTO project_base
  (id, project_code, project_name, owner_user_id, owner_dept_id, status, acceptance_status,
   creator, updater, deleted, tenant_id)
VALUES
  (910000, 'E2E-BPM-PROJECT', 'BPM真实流转验证项目', 1, 103, 'active', 'pending',
   'system', 'system', b'0', 1);

INSERT INTO project_material
  (id, material_code, material_name, unit, safe_stock, max_stock, current_stock, available_stock,
   reference_price, status, creator, updater, deleted, tenant_id)
VALUES
  (910000, 'E2E-BPM-MATERIAL', 'BPM真实流转验证物料', '件', 10, 200, 100, 100,
   5.00, 0, 'system', 'system', b'0', 1);
