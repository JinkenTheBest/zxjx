# 04 部门、权限与数据权限设计

## 4.1 权限目标

系统必须同时支持三类权限：

1. 菜单权限：能不能看到页面。
2. 按钮权限：能不能新增、编辑、审批、导出。
3. 数据权限：能看到哪些业务数据。

只做菜单权限是不够的，因为车间人员不能看到其它车间的项目和申请。

## 4.2 部门模型

部门是树结构：

```text
公司
  ├─ 生产部
  │   ├─ 维修一车间
  │   ├─ 维修二车间
  │   └─ 加工车间
  ├─ 采购部
  ├─ 财务部
  └─ 管理层
```

关系：

```text
sys_dept 1:N sys_user
```

一个用户只属于一个主部门。不要做用户-部门 N:N。

## 4.3 用户模型

用户字段包含：

- 所属部门 `dept_id`
- 主角色 `role_id`
- 姓名、手机号、账号、密码、状态

关系：

```text
sys_user N:1 sys_dept
sys_user N:1 sys_role
```

一个用户一个主角色。兼任场景通过复合角色解决，例如“车间主管兼统计”。

## 4.4 角色模型

角色建议：

| 角色编码 | 角色名称 | 说明 |
|---|---|---|
| ADMIN | 系统管理员 | 全部权限 |
| PROD_ADMIN | 生产部管理员 | 管理项目和工序 |
| DISPATCHER | 生产调度 | 分配项目和工序 |
| WORKSHOP_MANAGER | 车间主管 | 查看本车间，处理审批 |
| WORKSHOP_STAT | 车间统计 | 报工、申请、查看本部门 |
| WORKER | 维修人员 | 查看自己的工序和申请 |
| PURCHASE | 采购人员 | 查看领料申请并处理采购确认审批节点 |
| FINANCE | 财务人员 | 查看费用申请并处理财务确认审批节点 |
| LEADER | 领导查看 | 查看全局报表 |

## 4.5 权限模型

权限表支持三种类型：

```text
MENU    菜单
BUTTON  按钮
API     接口
```

关系：

```text
sys_role N:N sys_permission
```

这是第一版唯一允许的 N:N。

## 4.6 数据权限模型

数据权限表：

```text
sys_role_data_scope
  role_id
  resource_code
  scope_type
```

资源类型：

```text
PROJECT
PROCESS
WORK_REPORT
MATERIAL_APPLY
EXPENSE_APPLY
APPROVAL_TASK
DASHBOARD
```

数据范围：

| 范围 | 含义 |
|---|---|
| ALL | 全部数据 |
| DEPT_TREE | 本部门及下级部门 |
| DEPT | 本部门 |
| ASSIGNED | 分配给我的 |
| SELF | 我创建/我提交/我负责 |
| NONE | 不可见 |

## 4.7 角色数据权限建议

| 角色 | PROJECT | PROCESS | WORK_REPORT | MATERIAL_APPLY | EXPENSE_APPLY | DASHBOARD |
|---|---|---|---|---|---|---|
| ADMIN | ALL | ALL | ALL | ALL | ALL | ALL |
| LEADER | ALL | ALL | ALL | ALL | ALL | ALL |
| PROD_ADMIN | ALL | ALL | ALL | ALL | ALL | ALL |
| DISPATCHER | ALL | ALL | ALL | ALL | ALL | ALL |
| WORKSHOP_MANAGER | DEPT_TREE | DEPT_TREE | DEPT_TREE | DEPT_TREE | DEPT_TREE | DEPT_TREE |
| WORKSHOP_STAT | DEPT | DEPT | DEPT | DEPT | DEPT | DEPT |
| WORKER | ASSIGNED | ASSIGNED | SELF | SELF | SELF | SELF |
| PURCHASE | NONE | NONE | NONE | ALL | NONE | MATERIAL_APPLY |
| FINANCE | NONE | NONE | NONE | NONE | ALL | EXPENSE_APPLY |

说明：采购人员主要处理领料申请，财务人员主要处理费用申请。是否允许他们查看项目详情，可以在业务中做只读详情接口，但不要给全项目管理权限。

## 4.8 数据权限查询算法

### PROJECT 资源

```text
ALL：不过滤。
DEPT_TREE：owner_dept_id 在当前部门及下级部门，或存在工序 assigned_dept_id 在当前部门及下级部门。
DEPT：owner_dept_id = 当前部门，或存在工序 assigned_dept_id = 当前部门。
ASSIGNED：owner_user_id = 当前用户，或存在工序 assigned_user_id = 当前用户。
SELF：registrar_user_id = 当前用户。
NONE：返回空。
```

### PROCESS 资源

```text
ALL：不过滤。
DEPT_TREE：assigned_dept_id 在当前部门及下级部门。
DEPT：assigned_dept_id = 当前部门。
ASSIGNED：assigned_user_id = 当前用户。
SELF：assigned_user_id = 当前用户。
NONE：返回空。
```

### WORK_REPORT 资源

```text
ALL：不过滤。
DEPT_TREE：report_dept_id 在当前部门及下级部门。
DEPT：report_dept_id = 当前部门。
ASSIGNED：report_user_id = 当前用户。
SELF：report_user_id = 当前用户。
NONE：返回空。
```

### APPLY 资源

```text
ALL：不过滤。
DEPT_TREE：applicant_dept_id 在当前部门及下级部门。
DEPT：applicant_dept_id = 当前部门。
ASSIGNED：当前用户是申请人、项目负责人、工序负责人或审批任务处理人。
SELF：applicant_user_id = 当前用户。
NONE：返回空。
```

## 4.9 后端权限落点

每个列表接口必须执行：

```text
1. 获取当前用户。
2. 获取当前用户角色。
3. 按 resource_code 找到 scope_type。
4. 将 scope_type 转换成 SQL 条件。
5. 查询数据。
```

每个动作接口必须执行：

```text
1. 校验菜单/按钮/API 权限。
2. 校验数据是否在可操作范围内。
3. 校验业务状态。
4. 执行业务动作。
```

例如审批：

```text
用户能看到审批页面 != 用户能审批这条任务。
必须检查 approval_task.approver_user_id = 当前用户 且 status = PENDING。
```
