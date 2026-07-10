# 08 开发规范

## 8.1 通用规范

- 后端使用统一返回对象 `ApiResponse<T>`。
- 列表接口使用分页对象 `PageResult<T>`。
- 所有枚举必须定义 enum，不允许散落字符串。
- Controller 不写业务逻辑。
- Service 方法必须表达业务动作，例如 `submitApply`、`approveTask`。
- 修改业务状态必须加事务。
- 所有关键操作记录操作日志。

## 8.2 包命名建议

```text
com.company.repair.common
com.company.repair.system
com.company.repair.project
com.company.repair.process
com.company.repair.report
com.company.repair.apply
com.company.repair.approval
com.company.repair.dashboard
com.company.repair.file
```

## 8.3 DTO / VO 规则

新增 DTO：

```text
ProjectCreateDTO
ApplyCreateDTO
WorkReportCreateDTO
```

修改 DTO：

```text
ProjectUpdateDTO
ApplyUpdateDTO
```

查询 DTO：

```text
ProjectListQuery
ApplyListQuery
WorkReportListQuery
```

返回 VO：

```text
ProjectListVO
ProjectDetailVO
ApplyDetailVO
ApprovalTaskVO
```

禁止直接返回 Entity。

## 8.4 状态更新规则

状态更新必须集中在 Service，不允许 Controller 或 Mapper 直接改状态。

示例：

```java
projectService.startProject(projectId);
applyService.submitApply(applyId);
approvalService.approveTask(taskId, comment);
```

## 8.5 事务规则

必须使用事务的场景：

- 提交申请单并生成审批实例。
- 审批通过并生成下一节点任务。
- 审批驳回并取消其它任务。
- 申请单变更生成新版本。
- 报工后更新工序进度和项目进度。

## 8.6 数据权限规则

每个列表接口必须调用数据权限服务。

禁止：

```java
projectMapper.selectList(null);
```

必须：

```java
ProjectListQuery query = ...;
dataScopeService.applyProjectScope(query, currentUser);
projectMapper.selectProjectPage(query);
```

## 8.7 申请单版本规则

禁止：

```text
审批中 apply 直接 update 原字段。
```

必须：

```text
旧版本 SUPERSEDED
旧待办 CANCELLED
复制申请单和明细生成新版本
新版本重新提交审批
```

## 8.8 错误处理

常见错误：

| 错误码 | 场景 |
|---|---|
| 400 | 参数错误 |
| 401 | 未登录 |
| 403 | 无权限 |
| 404 | 数据不存在 |
| 409 | 状态冲突 |
| 500 | 系统错误 |

状态冲突示例：

- 审批中的申请单不能直接编辑。
- 已确认申请单不能变更。
- 非待办审批人不能审批任务。
- 已审批任务不能重复审批。

## 8.9 日志规则

关键动作必须记录：

```text
项目新增、修改、分配、开工、完工
工序分配、开工、完工
报工新增、修改、撤销
申请单新增、提交、变更、取消
审批通过、审批驳回
采购/财务确认
用户登录、退出、重置密码
```

## 8.10 测试规则

至少测试：

- 用户登录。
- 不同角色菜单权限。
- 不同角色数据权限。
- 项目 CRUD。
- 工序分配。
- 手机报工。
- 申请单提交。
- 审批通过。
- 审批驳回。
- 申请单变更重新审批。
- 采购/财务确认。

## 8.11 禁止事项

- 禁止接钉钉。
- 禁止新增无业务证明的 N:N 表。
- 禁止跳过数据权限。
- 禁止直接修改审批中申请单。
- 禁止把权限只做在前端。
- 禁止硬删除业务主表。
- 禁止接口返回密码哈希。
- 禁止将管理员 ID 写死到代码里。
