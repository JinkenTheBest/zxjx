# AGENTS.md - 维修/加工项目管理系统 Codex 开发指令

## 0. 项目定位

开发一个面向煤矿机械维修/加工业务的项目管理系统。系统用于生产部登记维修/加工项目，分配到车间和工序，车间统计人员或维修人员通过手机上报进度、工时、材料和费用，系统内完成领料/费用审批，并通过报表查看进度和成本情况。

本项目第一版不接钉钉、不接库存、不接财务、不做 SaaS 多租户。重点是把业务主链路、部门权限、数据权限、申请单版本和系统内审批做稳定。

## 1. 不可违反的架构原则

1. 前后端分离：后端只提供 REST API，前端通过 Axios 调用接口。
2. PC 管理后台和手机 H5 都使用 API，不允许后端渲染页面。
3. 数据模型优先，先完成数据库、实体、DTO、状态枚举，再写业务页面。
4. 业务关系优先使用 1:N。没有明确业务证明，不允许新增 N:N 中间表。
5. 第一版唯一允许的 N:N 是 `sys_role_permission`。
6. 用户只有一个主部门：`sys_user.dept_id`。
7. 用户只有一个主角色：`sys_user.role_id`。如果基座自带用户-角色 N:N，第一版必须通过业务规则限制为单角色。
8. 项目不直接绑定多个部门或多个人。跨部门协作通过“项目工序”体现。
9. 工序不直接绑定多个人。工序有一个主负责人，其他实际参与人员通过报工记录体现。
10. 申请单一旦提交审批，不允许原地修改；变更必须复制生成新版本。
11. 审批全部在本系统内完成，不调用钉钉审批 API。
12. 所有数据查询必须经过数据权限过滤，不能只做菜单权限。

## 2. 技术栈约束

后端建议：

- Java 8
- Spring Boot 3.x
- MyBatis Plus
- MySQL 8
- Redis，可选，用于 token 黑名单、验证码或缓存
- JWT 登录认证
- Knife4j / springdoc-openapi 生成 API 文档
- Maven 多模块或单模块均可，但包结构必须清晰

前端建议：

- Vue 3
- TypeScript
- Vite
- Element Plus，用于 PC 后台
- Vant 或轻量自定义组件，用于手机 H5
- Pinia
- Vue Router
- Axios
- ECharts

部署建议：

- Docker Compose
- Nginx 反向代理前端静态文件和后端 API
- MySQL 独立容器或云数据库
- 文件存储第一版可用本地目录，后续可替换 MinIO/OSS

## 3. 推荐仓库结构

```text
repair-project-system/
  AGENTS.md
  README.md
  backend/
    pom.xml
    src/main/java/com/company/repair/
      RepairApplication.java
      common/
      system/
      project/
      process/
      report/
      apply/
      approval/
      file/
      dashboard/
    src/main/resources/
      application.yml
      mapper/
  web-admin/
    package.json
    src/
      api/
      router/
      stores/
      views/
      components/
      utils/
  mobile-h5/
    package.json
    src/
      api/
      router/
      stores/
      views/
      components/
      utils/
  db/
    schema.sql
    seed.sql
  api/
    openapi.yaml
  docs/
```

## 4. 后端分层规则

每个业务模块建议使用以下结构：

```text
module/
  controller/
  service/
  service/impl/
  mapper/
  entity/
  dto/
  vo/
  enums/
```

命名示例：

```text
ProjectController
ProjectService
ProjectServiceImpl
ProjectMapper
ProjectEntity
ProjectCreateDTO
ProjectUpdateDTO
ProjectListQuery
ProjectDetailVO
ProjectStatusEnum
```

规则：

- Controller 只做参数校验、权限注解和返回封装。
- Service 写业务规则和事务。
- Mapper 只写 SQL，不写业务判断。
- Entity 对应数据库表。
- DTO 对应请求参数。
- VO 对应前端响应。
- 禁止把 Entity 直接返回给前端。
- 事务必须放在 Service 层。

## 5. 必须实现的数据主线

```text
Department 1:N User
Role 1:N User
Role N:N Permission
Role 1:N DataScope

Project 1:N ProjectProcess
ProjectProcess 1:N WorkReport
ProjectProcess 1:N Apply
Apply 1:N ApplyItem
Apply 1:1 ApprovalInstance
ApprovalInstance 1:N ApprovalTask
BusinessObject 1:N FileAttachment
```

禁止第一版新增以下表：

```text
sys_user_dept
sys_user_role
biz_project_user
biz_project_dept
biz_process_user
biz_apply_approver
file_biz_relation
```

如果使用的开源基座默认带有 `sys_user_role`，可以保留基座表，但第一版 UI 和 Service 层必须限制每个用户只有一个主角色，并以 `sys_user.role_id` 为准。

## 6. 状态机优先级

编码前必须先定义枚举，不能在业务代码里散落字符串。

重点状态：

- 项目状态：REGISTERED、ASSIGNED、IN_PROGRESS、FINISHED、WAREHOUSED、CLOSED、CANCELLED
- 工序状态：PENDING、IN_PROGRESS、PAUSED、FINISHED、REWORK、CANCELLED
- 报工状态：NORMAL、REVOKED
- 申请状态：DRAFT、SUBMITTED、APPROVING、APPROVED、REJECTED、CANCELLED、SUPERSEDED、CONFIRMED
- 审批实例状态：APPROVING、APPROVED、REJECTED、CANCELLED、SUPERSEDED
- 审批任务状态：PENDING、APPROVED、REJECTED、CANCELLED、SKIPPED
- 数据范围：ALL、DEPT_TREE、DEPT、ASSIGNED、SELF、NONE

## 7. 开发顺序

按下面顺序实现，不要跳过数据库和权限直接做页面：

1. 初始化项目、登录、JWT、统一返回、统一异常。
2. 建表并生成 Entity、Mapper、基础 Service。
3. 部门、用户、角色、权限、数据权限。
4. 项目管理、工序模板、项目工序。
5. 手机报工。
6. 申请单、申请单明细、申请单版本机制。
7. 系统内审批流、待办、审批动作。
8. 报表统计。
9. PC 后台页面。
10. 手机 H5 页面。
11. 联调、权限测试、部署脚本、验收。

## 8. 数据权限硬约束

每个列表接口必须调用数据权限服务，不允许直接全表查询。

推荐方法：

```java
DataScope scope = dataScopeService.getScope(currentUser, ResourceCode.PROJECT);
query.applyDataScope(scope);
```

资源类型至少包括：

```text
PROJECT
PROCESS
WORK_REPORT
MATERIAL_APPLY
EXPENSE_APPLY
APPROVAL_TASK
DASHBOARD
```

## 9. 申请单版本硬约束

申请单提交后禁止原地修改。

正确逻辑：

```text
DRAFT：允许直接编辑。
APPROVING：变更时旧版本 SUPERSEDED，旧审批任务 CANCELLED，复制生成新版本重新提交。
APPROVED：变更时复制生成新版本，新版本审批通过后旧版本 SUPERSEDED。
CONFIRMED：第一版不允许修改。
```

所有统计默认只统计：

```sql
latest_flag = 1
AND status IN ('APPROVED', 'CONFIRMED')
```

## 10. 前端要求

PC 后台：

- 项目登记、编辑、详情、分配
- 工序模板、项目工序
- 报工记录
- 领料申请
- 费用申请
- 审批待办
- 报表看板
- 部门、用户、角色、权限

手机 H5：

- 登录
- 我的工序
- 工序详情
- 进度上报
- 领料申请
- 费用申请
- 我的申请
- 我的审批

移动端不要做复杂后台能力，只做现场人员高频操作。

## 11. API 规则

统一返回：

```json
{
  "code": 0,
  "message": "ok",
  "data": {}
}
```

分页返回：

```json
{
  "code": 0,
  "message": "ok",
  "data": {
    "records": [],
    "total": 0,
    "pageNo": 1,
    "pageSize": 20
  }
}
```

错误码建议：

```text
0 成功
400 参数错误
401 未登录或 token 失效
403 无权限
404 数据不存在
409 状态冲突，例如审批中申请单不能原地修改
500 服务端异常
```

## 12. 禁止事项

- 禁止接入钉钉。
- 禁止把审批状态放在前端判断，后端必须校验。
- 禁止为了“多人协作”新增项目-人员 N:N。
- 禁止为了“部门可见范围”新增角色-部门 N:N。
- 禁止绕过数据权限直接返回全量项目。
- 禁止原地修改审批中的申请单。
- 禁止直接删除已有业务数据，使用逻辑删除或状态作废。
- 禁止前端直接拼接未授权的 API。
- 禁止在代码中硬编码管理员用户 id。

## 13. 完成标准

MVP 完成标准：

1. 用户可登录 PC 和手机 H5。
2. 管理员可维护部门、用户、角色、权限。
3. 生产部可登记项目并分配工序。
4. 车间人员可在手机端查看自己的工序并报工。
5. 车间人员可发起领料/费用申请。
6. 审批人可在系统内处理待办。
7. 申请单支持变更后重新审批。
8. 领导可查看项目进度、工时、材料、费用报表。
9. 数据权限测试通过。
10. 100 人内使用无明显性能问题。
