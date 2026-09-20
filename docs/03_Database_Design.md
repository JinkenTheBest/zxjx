# 03 数据库设计

## 3.1 设计原则

本项目数据库设计必须遵守以下原则：

1. 业务主链路清晰优先，避免提前过度抽象。
2. 除角色-权限外，第一版不使用 N:N 中间表。
3. 部门、用户、项目、工序、报工、申请、审批都按 1:N 建模。
4. 跨部门项目通过项目工序体现，不通过项目-部门 N:N 表体现。
5. 多人参与通过报工记录体现，不通过工序-人员 N:N 表体现。
6. 申请单变更通过版本链体现，不直接覆盖原数据。
7. 所有主业务表都必须有 `created_at`、`updated_at`、`deleted` 或状态字段。
8. 业务编号使用独立字段，例如 `project_no`、`apply_no`，不要直接暴露数据库 id。

## 3.2 核心关系

```text
sys_dept 1:N sys_user
sys_role 1:N sys_user
sys_role N:N sys_permission
sys_role 1:N sys_role_data_scope

biz_project 1:N biz_project_process
biz_project_process 1:N biz_work_report
biz_project_process 1:N biz_apply
biz_apply 1:N biz_apply_item
biz_apply 1:1 approval_instance
approval_instance 1:N approval_task
业务对象 1:N file_attachment
```

## 3.3 禁止新增的表

第一版不要新增以下表：

```text
sys_user_dept
sys_user_role
biz_project_user
biz_project_dept
biz_process_user
biz_process_dept
biz_apply_approver
file_biz_relation
```

如果某个需求看起来需要这些表，先用下面方式解决：

| 看似需要 | 正确处理 |
|---|---|
| 一个项目多个车间 | 项目下面多个工序，每个工序分配一个车间 |
| 一个工序多人参与 | 工序一个主负责人，其他人用报工体现 |
| 一个员工参与多个项目 | 通过报工和工序负责人自然体现 |
| 一个角色看多个部门 | 使用 DEPT_TREE 或 ALL，不做自定义角色-部门 N:N |
| 一个附件挂多个业务 | 第一版不复用附件，业务单据各自上传 |

## 3.4 表清单

| 表名 | 说明 |
|---|---|
| sys_dept | 部门树 |
| sys_user | 用户，一个用户一个主部门、一个主角色 |
| sys_role | 角色 |
| sys_permission | 菜单、按钮、API 权限 |
| sys_role_permission | 角色权限关联，唯一允许 N:N |
| sys_role_data_scope | 角色数据权限范围 |
| biz_project | 项目主表 |
| biz_process_template | 工序模板 |
| biz_process_template_step | 工序模板步骤 |
| biz_project_process | 项目工序 |
| biz_work_report | 报工记录 |
| biz_apply | 申请单主表 |
| biz_apply_item | 申请单明细 |
| approval_flow | 审批流程配置 |
| approval_flow_step | 审批节点配置 |
| approval_instance | 审批实例 |
| approval_task | 审批任务 |
| file_attachment | 附件 |

## 3.5 关键表字段说明

### 3.5.1 sys_dept

- `id`：部门 ID。
- `parent_id`：上级部门 ID。
- `ancestors`：上级路径，例如 `0,1,5`，用于快速查询下级部门。
- `dept_name`：部门名称。
- `dept_type`：部门类型，例如 COMPANY、PRODUCTION、WORKSHOP、PURCHASE、FINANCE。
- `manager_user_id`：部门负责人。

关系：`sys_dept 1:N sys_user`。

### 3.5.2 sys_user

- `dept_id`：所属主部门。
- `role_id`：主角色。
- `username`：登录账号。
- `password_hash`：密码哈希。
- `real_name`：姓名。
- `mobile`：手机号。
- `status`：状态。

关系：`sys_user N:1 sys_dept`，`sys_user N:1 sys_role`。

### 3.5.3 biz_project

- `project_no`：项目编号，唯一。
- `project_name`：项目名称。
- `project_type`：REPAIR / PROCESS。
- `business_user_id`：业务员。
- `registrar_user_id`：登记人。
- `owner_dept_id`：主负责部门。
- `owner_user_id`：主负责人。
- `project_content`：项目内容。
- `planned_finish_date`：计划完工日期。
- `progress_percent`：项目进度。
- `status`：项目状态。

项目只有一个主负责部门和一个主负责人。跨部门工作通过 `biz_project_process` 表体现。

### 3.5.4 biz_project_process

- `project_id`：所属项目。
- `step_no`：工序顺序。
- `step_name`：工序名称。
- `assigned_dept_id`：分配部门。
- `assigned_user_id`：主负责人，可为空。
- `progress_percent`：工序进度。
- `status`：工序状态。

工序只分配给一个部门和一个主负责人。多人参与通过 `biz_work_report` 体现。

### 3.5.5 biz_work_report

- `project_id`：项目 ID，冗余保存便于统计。
- `process_id`：工序 ID。
- `report_user_id`：报工人。
- `report_dept_id`：报工人部门。
- `report_date`：报工日期。
- `work_hours`：工时。
- `progress_percent`：本次报工后的进度。
- `report_content`：工作内容。

### 3.5.6 biz_apply

- `root_apply_id`：版本链根申请单。
- `parent_apply_id`：上一版本申请单。
- `version_no`：版本号，1、2、3。
- `latest_flag`：是否最新版本。
- `apply_no`：申请单号，同一版本链可共享前缀。
- `apply_type`：MATERIAL / EXPENSE。
- `project_id`：项目 ID。
- `process_id`：工序 ID。
- `applicant_user_id`：申请人。
- `applicant_dept_id`：申请部门。
- `total_amount`：总金额。
- `status`：申请状态。

审批中的申请单禁止原地修改。变更时复制生成新版本。

## 3.6 索引建议

必须建立索引：

```sql
biz_project(project_no)
biz_project(status, owner_dept_id)
biz_project_process(project_id)
biz_project_process(assigned_dept_id, assigned_user_id)
biz_work_report(project_id, process_id)
biz_work_report(report_user_id, report_date)
biz_apply(apply_no)
biz_apply(project_id, process_id)
biz_apply(applicant_user_id, status)
biz_apply(apply_type, status)
approval_task(approver_user_id, status)
file_attachment(biz_type, biz_id)
```

## 3.7 完整 SQL

完整 MySQL 建表脚本见：

```text
db/schema.sql
```
