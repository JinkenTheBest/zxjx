# 六类详情统一操作轨迹设计

**状态：** 已获产品确认
**适用任务：** `UI-P1-004`
**权威基线：** `0c10fa66bc88b3cf72e9bdd2629b35c2878856c6`

## 1. 目标与已确认口径

在 PC 项目档案、合同、费用申请、领料申请、计划审批、工作汇报六类详情中提供统一操作轨迹，并保持服务端授权、项目数据范围和租户隔离。

已确认展示口径：

- 项目详情：项目自身状态流转/删除，以及该项目对应的合同绑定、解绑、转移。
- 合同详情：只显示 `contract_void`；绑定、解绑、转移不在合同详情重复展示。
- 费用详情：现有 `cost_apply_delete/submit/change/approve/reject`。
- 领料详情：现有 `material_requisition_delete/submit/change/approve/reject`。
- 计划详情：现有 `plan_create/update/submit/withdraw/approve/reject`，后续草稿取消加入 `plan_cancel`。
- 工作汇报详情：首包只记录并展示当前真实存在的“创建工作汇报”动作；不虚构 update/delete/submit/approve/reject 入口。

本任务只做操作轨迹，不顺手增加创建/修改时间等其它“现值信息”面板。

## 2. 后端读取契约

### 2.1 对象详情分页

保留 `GET /project/operation-log/page`，请求仍为 `projectId + objectCode + bizId + pageNo + pageSize`。首包放行：

- `project_product_outbound`
- `project_delivery_signoff`
- `project_cost_apply`
- `project_material_requisition`
- `project_plan_approval`
- `project_work_report`

服务端必须先验证项目可见且未逻辑删除，再按 objectCode 验证 bizId 对象确实属于 projectId；不能信任前端传入 projectId。分页过滤在 SQL/DataPermission 层完成，禁止分页后 Java 过滤。

该 object scope allowlist 到此冻结：不放行 `project` 或 `project_contract`。项目自身动作与合同绑定类只能经 project scope 读取；`contract_void` 只能经 contract scope 读取。旧三元组入口必须继续拒绝越界 objectCode 或与该 objectCode 不匹配的动作，不能用它绕过专用父对象授权。`project_work_report` 可在写入包部署前合法返回空页，但不得制造或宣称存在创建日志。

### 2.2 项目详情分页

新增 `GET /project/operation-log/project-page?projectId=...`：

- `object_code='project' AND project_id=projectId AND biz_id=projectId`；
- 或 `object_code='project_contract' AND project_id=projectId AND action_type IN ('contract_bind','contract_unbind','contract_transfer')`。

接口先验证当前账号对 projectId 的数据范围；合同作废不得混入项目详情。两分支必须作为一个带括号的 SQL OR 条件，在数据库过滤后再分页；LIST 与 COUNT 必须复用完全相同的 WHERE、租户和数据权限条件。合同绑定类日志的 bizId 是合同 ID，不得误写或比较成 projectId；任何同 project_id 但 actionType 不在三项集合内的合同日志均不得串入。

### 2.3 合同详情分页

新增 `GET /project/operation-log/contract-page?contractId=...`：

- 只查询 `object_code='project_contract'`；
- `biz_id=contractId`；
- `project_id IS NULL`；
- `action_type='contract_void'`。

授权以合同本身的当前租户和可见性为准，不能借任意 projectId 授权。多项目合同的作废日志只出现一次且只出现在合同详情。

三种 scope 的职责互斥：object scope 只读六类对象 allowlist；project scope 只读 `project` 和三种合同 association 动作；contract scope 只读 `project_id IS NULL` 的 `contract_void`。公共服务应使用显式方法/参数类型表达 scope，禁止一个万能请求对象根据字符串猜分支。

## 3. 安全与非泄漏语义

- Controller 保留 `project:operation-log:query` 权限门禁。
- 项目范围继续由 `ProjectResourceDataPermissionRule` 和租户拦截器在 SQL 层执行。
- 对象详情额外校验 bizId 与 projectId 的真实归属。
- 隐藏项目、逻辑删除项目、跨租户对象、伪造 projectId/bizId 均采用统一不存在/无权语义，不回显隐藏对象标识。
- 合同专用查询不允许通过 projectId 绕过合同可见性。
- 响应继续不暴露 `beforeSnapshot/afterSnapshot`。

## 4. 工作汇报写日志

`ProjectWorkReportServiceImpl.createWorkReport` 在工作汇报及其关联任务更新成功的同一事务中写一条：

- objectCode：`project_work_report`
- actionType：`work_report_create`
- actionName：`创建工作汇报`
- projectId：由真实工序任务取得
- bizId：新工作汇报 ID
- operator：来自登录上下文/既有服务参数

快照只允许最小非敏感元数据：reportId、projectId、processTaskId、reportUserId、reportDeptId、reportDate、workHours、progressPercent、status。禁止写 reportContent、problemDesc、nextPlan、attachmentUrls、完整请求 DTO 或客户端提供的操作人。插入失败必须让创建事务失败；重试/幂等不得产生重复成功日志。

## 5. PC 共享组件

`ProjectOperationLogPanel` 支持三种显式 scope：

- `object`：projectId + objectCode + bizId；
- `project`：projectId；
- `contract`：contractId。

组件只负责请求、分页、竞态保护、加载/空态/错误/重试和时间线渲染，不做授权推断或前端过滤。既有 outbound/signoff 调用保持兼容。

页面接线分包：

1. 共享 API/组件契约。
2. 项目 + 合同详情。
3. 费用 + 领料 + 计划详情。
4. 工作汇报详情。

## 6. UI 状态

- 首屏 loading 不显示假空态。
- `total=0/list=[]` 显示明确“暂无操作记录”。
- HTTP/CommonResult/网络失败显示错误和“重试”，不得伪装空列表。
- 重试成功后恢复分页；旧成功数据在刷新失败时保留。
- 快速切换详情时，旧请求不得覆盖新 bizId/projectId/contractId 的时间线。
- 无 `project:operation-log:query` 时不发请求并保持既有权限门禁，不以按钮隐藏替代后端授权。

## 7. 分包顺序

1. `UI-P1-004-PC-R1`：共享 API + `ProjectOperationLogPanel` scope 契约和真实 SFC/Node 行为测试。
2. `UI-P1-004-BE-R1`：对象详情 allowlist、归属校验、项目/合同 SQL 查询服务与安全测试。
3. `UI-P1-004-BE-R2`：工作汇报 create 最小日志写入与事务测试。
4. `UI-P1-004-PC-R2/R3/R4`：按页面小包接线。
5. server/nginx 热部署后，QA 数据前置和 UI 六类真实 E3 并行执行。

## 8. 验收

- Service/MyBatis：object scope 六类正常分页且拒绝 project/project_contract；父对象归属；隐藏、逻辑删除、跨租户、伪造三元组；project scope 精确 OR 为项目自身动作 + 三种合同 association，合同 bizId 为合同 ID 且 COUNT/LIST 同 WHERE；contract scope 仅 NULL projectId 的 contract_void；SQL 先过滤后分页。
- 写日志：工作汇报创建成功一条、失败回滚零条、幂等不重复、敏感字段不落库。
- PC 自动化：三 scope 请求参数；空态/失败/重试/保留旧数据；快速切换竞态；permission gate；六页面接线。
- E3：真实 A/B 账号分别验证首屏、分页、错误/重试、未认证深链和跨租户不存在语义；记录 HTTP status、CommonResult code/msg、DOM 和脱敏业务标识，不读取或输出 token。
