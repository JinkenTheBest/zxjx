USE repair_project;

-- 角色初始化
INSERT INTO sys_role (id, role_code, role_name, sort_no, status) VALUES
(1, 'ADMIN', '系统管理员', 1, 1),
(2, 'PROD_ADMIN', '生产部管理员', 2, 1),
(3, 'DISPATCHER', '生产调度', 3, 1),
(4, 'WORKSHOP_MANAGER', '车间主管', 4, 1),
(5, 'WORKSHOP_STAT', '车间统计', 5, 1),
(6, 'WORKER', '维修人员', 6, 1),
(7, 'PURCHASE', '采购人员', 7, 1),
(8, 'FINANCE', '财务人员', 8, 1),
(9, 'LEADER', '领导查看', 9, 1);

-- 部门初始化
INSERT INTO sys_dept (id, parent_id, ancestors, dept_name, dept_type, sort_no, status) VALUES
(1, 0, '0', '公司', 'COMPANY', 1, 1),
(2, 1, '0,1', '生产部', 'PRODUCTION', 2, 1),
(3, 2, '0,1,2', '维修一车间', 'WORKSHOP', 3, 1),
(4, 2, '0,1,2', '维修二车间', 'WORKSHOP', 4, 1),
(5, 2, '0,1,2', '加工车间', 'WORKSHOP', 5, 1),
(6, 1, '0,1', '采购部', 'PURCHASE', 6, 1),
(7, 1, '0,1', '财务部', 'FINANCE', 7, 1),
(8, 1, '0,1', '管理层', 'OTHER', 8, 1);

-- 管理员用户。密码哈希请在实际项目中重新生成。
INSERT INTO sys_user (id, dept_id, role_id, username, password_hash, real_name, mobile, status) VALUES
(1, 1, 1, 'admin', '$2a$10$replace_this_hash_in_real_project', '系统管理员', '13800000000', 1);

-- 权限样例。真实项目可继续补充。
INSERT INTO sys_permission (id, parent_id, permission_type, permission_code, permission_name, route_path, component_path, sort_no, visible, status) VALUES
(1, 0, 'MENU', 'dashboard:view', '首页看板', '/dashboard', 'dashboard/index', 1, 1, 1),
(2, 0, 'MENU', 'project:menu', '项目管理', '/project', 'layout/router-view', 2, 1, 1),
(3, 2, 'BUTTON', 'project:list', '项目列表', NULL, NULL, 1, 0, 1),
(4, 2, 'BUTTON', 'project:create', '新增项目', NULL, NULL, 2, 0, 1),
(5, 2, 'BUTTON', 'project:update', '修改项目', NULL, NULL, 3, 0, 1),
(6, 2, 'BUTTON', 'project:assign', '分配项目', NULL, NULL, 4, 0, 1),
(7, 0, 'MENU', 'process:menu', '工序管理', '/process', 'layout/router-view', 3, 1, 1),
(8, 0, 'MENU', 'report:menu', '报工管理', '/work-report', 'work-report/index', 4, 1, 1),
(9, 0, 'MENU', 'apply:menu', '申请管理', '/apply', 'apply/index', 5, 1, 1),
(10, 9, 'BUTTON', 'apply:create', '新增申请', NULL, NULL, 1, 0, 1),
(11, 9, 'BUTTON', 'apply:submit', '提交申请', NULL, NULL, 2, 0, 1),
(12, 0, 'MENU', 'approval:menu', '审批管理', '/approval', 'approval/index', 6, 1, 1),
(13, 12, 'BUTTON', 'approval:approve', '审批通过', NULL, NULL, 1, 0, 1),
(14, 12, 'BUTTON', 'approval:reject', '审批驳回', NULL, NULL, 2, 0, 1),
(15, 0, 'MENU', 'system:menu', '系统管理', '/system', 'layout/router-view', 99, 1, 1);

-- 管理员全部权限
INSERT INTO sys_role_permission (role_id, permission_id)
SELECT 1, id FROM sys_permission;

-- 管理员和领导数据权限样例
INSERT INTO sys_role_data_scope (role_id, resource_code, scope_type) VALUES
(1, 'PROJECT', 'ALL'), (1, 'PROCESS', 'ALL'), (1, 'WORK_REPORT', 'ALL'), (1, 'MATERIAL_APPLY', 'ALL'), (1, 'EXPENSE_APPLY', 'ALL'), (1, 'APPROVAL_TASK', 'ALL'), (1, 'DASHBOARD', 'ALL'),
(9, 'PROJECT', 'ALL'), (9, 'PROCESS', 'ALL'), (9, 'WORK_REPORT', 'ALL'), (9, 'MATERIAL_APPLY', 'ALL'), (9, 'EXPENSE_APPLY', 'ALL'), (9, 'APPROVAL_TASK', 'NONE'), (9, 'DASHBOARD', 'ALL'),
(4, 'PROJECT', 'DEPT_TREE'), (4, 'PROCESS', 'DEPT_TREE'), (4, 'WORK_REPORT', 'DEPT_TREE'), (4, 'MATERIAL_APPLY', 'DEPT_TREE'), (4, 'EXPENSE_APPLY', 'DEPT_TREE'), (4, 'APPROVAL_TASK', 'ASSIGNED'), (4, 'DASHBOARD', 'DEPT_TREE'),
(5, 'PROJECT', 'DEPT'), (5, 'PROCESS', 'DEPT'), (5, 'WORK_REPORT', 'DEPT'), (5, 'MATERIAL_APPLY', 'DEPT'), (5, 'EXPENSE_APPLY', 'DEPT'), (5, 'APPROVAL_TASK', 'ASSIGNED'), (5, 'DASHBOARD', 'DEPT'),
(6, 'PROJECT', 'ASSIGNED'), (6, 'PROCESS', 'ASSIGNED'), (6, 'WORK_REPORT', 'SELF'), (6, 'MATERIAL_APPLY', 'SELF'), (6, 'EXPENSE_APPLY', 'SELF'), (6, 'APPROVAL_TASK', 'ASSIGNED'), (6, 'DASHBOARD', 'SELF'),
(7, 'PROJECT', 'NONE'), (7, 'PROCESS', 'NONE'), (7, 'WORK_REPORT', 'NONE'), (7, 'MATERIAL_APPLY', 'ALL'), (7, 'EXPENSE_APPLY', 'NONE'), (7, 'APPROVAL_TASK', 'ASSIGNED'), (7, 'DASHBOARD', 'MATERIAL_APPLY'),
(8, 'PROJECT', 'NONE'), (8, 'PROCESS', 'NONE'), (8, 'WORK_REPORT', 'NONE'), (8, 'MATERIAL_APPLY', 'NONE'), (8, 'EXPENSE_APPLY', 'ALL'), (8, 'APPROVAL_TASK', 'ASSIGNED'), (8, 'DASHBOARD', 'EXPENSE_APPLY');

-- 审批流程样例
INSERT INTO approval_flow (id, flow_code, flow_name, biz_type, status) VALUES
(1, 'MATERIAL_APPLY_FLOW', '领料申请审批', 'MATERIAL_APPLY', 1),
(2, 'EXPENSE_APPLY_FLOW', '费用申请审批', 'EXPENSE_APPLY', 1);

INSERT INTO approval_flow_step (flow_id, step_no, step_name, approver_type, approver_role_id, approval_mode, required_flag) VALUES
(1, 1, '车间主管审批', 'DEPT_MANAGER', NULL, 'ANY', 1),
(1, 2, '生产部确认', 'FIXED_ROLE', 2, 'ANY', 1),
(1, 3, '采购确认', 'FIXED_ROLE', 7, 'ANY', 1),
(2, 1, '车间主管审批', 'DEPT_MANAGER', NULL, 'ANY', 1),
(2, 2, '生产部确认', 'FIXED_ROLE', 2, 'ANY', 1),
(2, 3, '财务确认', 'FIXED_ROLE', 8, 'ANY', 1);
