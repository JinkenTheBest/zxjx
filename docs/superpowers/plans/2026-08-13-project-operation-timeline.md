# Project Operation Timeline Implementation Plan

> **For Codex:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task.

**Goal:** 为 PC 六类业务详情提供安全、可分页、可重试的统一操作轨迹，合同作废与项目合同绑定动作按已确认页面口径分离，并补工作汇报创建日志。

**Architecture:** 后端提供 object/project/contract 三种显式查询 scope，先验证父对象可见性和归属，再在 SQL/DataPermission 层分页；PC 共享面板按 scope 调用，不在前端过滤。工作汇报只在真实 create 事务中写最小日志。

**Tech Stack:** Java 8, Spring Security, MyBatis-Plus, MySQL 8.4, Vue 3, Element Plus, Node/Vite SFC tests, Playwright E3.

---

## 约束

- 每个实施包最多 3 个生产文件；六页面按小包串行验收，不做一次性大改。
- 后端归属验证与 SQL 过滤是授权边界；前端 projectId、contractId、bizId 都不可信。
- 响应不得增加 beforeSnapshot/afterSnapshot；工作汇报日志不得持久化正文、问题、下一步、附件或完整 DTO。
- PC 固定会话完成一个包并经协调验收后，才可领取下一页面包。
- 三 scope 互斥：object 仅六类对象 allowlist，project 仅项目动作+合同 bind/unbind/transfer，contract 仅 NULL projectId 的 contract_void；旧三元组入口不得放行 project/project_contract。

### Task 1: PC 共享三 scope 契约（`UI-P1-004-PC-R1`）

**Files:**
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/api/project/operationLog/index.ts`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/shared/ProjectOperationLogPanel.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/shared/operationLogPanel.mjs`
- Test: `yudao-ui/yudao-ui-admin-vue3/tests/project/o7-operation-log-panel.test.mjs`

- [ ] **Step 1: 写真实控制器/SFC RED**

覆盖 object/project/contract 参数、permission gate、错误/重试、刷新失败保留旧数据、快速切 scope 丢弃旧响应。

```ts
type ProjectOperationLogScope =
  | { type: 'object'; projectId: number; objectCode: ObjectCode; bizId: number }
  | { type: 'project'; projectId: number }
  | { type: 'contract'; contractId: number }
```

运行：

```powershell
node --test tests/project/o7-operation-log-panel.test.mjs
```

预期：新 scope 请求与 stale-response 断言 RED。

- [ ] **Step 2: 扩展 API**

```ts
getPage(params)          // /project/operation-log/page
getProjectPage(params)   // /project/operation-log/project-page
getContractPage(params)  // /project/operation-log/contract-page
```

objectCode 联合类型加入 cost/material/plan/work-report，同时保留 outbound/signoff；不得加入 project/project_contract，二者只能由 project/contract 专用 scope 读取。

- [ ] **Step 3: 最小组件实现**

根据 discriminated union 选择请求函数；watch scope 全部标识；controller 使用 generation/requestId 丢弃旧响应。错误态显示可点击重试且保留旧 logs；无权限不发请求。

- [ ] **Step 4: GREEN、PC 全量 Node 和 build**

```powershell
node --test tests/project/o7-operation-log-panel.test.mjs
node --test tests/project/*.test.mjs
pnpm run build:local
```

- [ ] **Step 5: 单一提交**

只暂存上述 3 个生产文件和目标测试。

### Task 2: 后端对象详情归属校验（`UI-P1-004-BE-R1-A`）

**Files:**
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/operationlog/ProjectOperationLogServiceImpl.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/dal/mysql/operationlog/ProjectOperationLogMapper.java`
- Test: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/operationlog/ProjectOperationLogServiceImplTest.java`
- Test: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/framework/datapermission/ProjectOperationLogDataPermissionMyBatisTest.java`

- [ ] **Step 1: RED**：cost/material/plan/work-report 合法三元组成功；伪造 projectId、隐藏/删除/跨租户返回统一非泄漏结果；outbound/signoff 回归；object scope 的 project/project_contract 和动作不匹配请求稳定拒绝；work-report 写入包前合法空页但无伪造成功日志。
- [ ] **Step 2: 实现集中 allowlist 与逐对象归属校验**，先验证项目，再验证业务行 projectId；禁止仅依赖日志行或客户端参数；不要在该通用入口加入 project/project_contract。
- [ ] **Step 3: MyBatis/Service GREEN**，确认 total/list 在 SQL 层一致，不做 Java 后过滤。

### Task 3: 后端 project/contract scope 查询（`UI-P1-004-BE-R1-B`）

**Files:**
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/operationlog/ProjectOperationLogService.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/operationlog/ProjectOperationLogServiceImpl.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/dal/mysql/operationlog/ProjectOperationLogMapper.java`
- Test: target service/MyBatis tests above.

- [ ] **Step 1: RED**：项目只返回 `(project AND project_id=biz_id=projectId) OR (project_contract AND project_id=projectId AND actionType IN bind/unbind/transfer)`；绑定类 bizId 断言为合同 ID；任意其它同 project_id 日志不串入。合同只返回 NULL projectId 的 contract_void；多项目合同不复制 void。
- [ ] **Step 2: 添加 SQL 查询和父对象授权**。项目 scope 用 project 数据权限，并把完整两分支括号 OR、tenant、deleted、data-permission 条件放在 SQL；合同 scope 用合同服务/Mapper 的现有可见性语义，不能接收 projectId。
- [ ] **Step 3: 分页/排序/隔离 GREEN**，真实 MySQL 验证 project OR、contract NULL、合同 ID bizId、隐藏/跨租户与 LIST/COUNT 完全相同的过滤条件和 total。

### Task 4: 暴露两个专用 Controller 入口（`UI-P1-004-BE-R1-C`）

**Files:**
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/operationlog/ProjectOperationLogController.java`
- Test: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/controller/admin/operationlog/ProjectOperationLogControllerTest.java`

- [ ] **Step 1: RED**：`project-page` 必须 projectId>0；`contract-page` 必须 contractId>0；都要求 `project:operation-log:query`。
- [ ] **Step 2: 用 `@RequestParam` + `PageParam` 现有风格暴露接口**，不新增万能 VO 或复制授权逻辑到 Controller。
- [ ] **Step 3: MockMvc/方法安全测试 + project-biz compile**。

### Task 5: 工作汇报创建日志（`UI-P1-004-BE-R2`）

**Files:**
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/report/ProjectWorkReportServiceImpl.java`
- Test: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/report/ProjectWorkReportServiceImplTest.java`

- [ ] **Step 1: RED**：成功创建恰好一条 `project_work_report/work_report_create`；失败/回滚零条；敏感键集合不在 snapshot；重复请求不重复成功日志。
- [ ] **Step 2: 在现有 create 事务尾部写最小日志**，operator/projectId 从服务上下文和锁定任务取得，不信任 DTO。
- [ ] **Step 3: 单元 + 真实 MySQL 事务回滚验证**。

### Task 6: 项目与合同页面接线（`UI-P1-004-PC-R2`）

**Files:**
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/contract/index.vue`
- Test: `yudao-ui/yudao-ui-admin-vue3/tests/project/o7-operation-log-pages.test.mjs`

- [ ] 项目详情传 `{type:'project', projectId}`；合同详情传 `{type:'contract', contractId}`。
- [ ] 详情切换/关闭清理旧 timeline，失败不关闭业务详情。
- [ ] SFC 行为测试 + build。

### Task 7: 费用、领料、计划页面接线（`UI-P1-004-PC-R3`）

**Files:**
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/index.vue`
- Test: target page behavior test.

- [ ] 三页分别传真实 detail.projectId、objectCode、detail.id；不从列表旧行猜 projectId。
- [ ] 验证审批后刷新日志、错误重试和竞态。
- [ ] Node tests + build，随后协调验收再开始工作汇报页。

### Task 8: 工作汇报页面接线（`UI-P1-004-PC-R4`）

**Files:**
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/workReport/index.vue`
- Test: target page behavior test.

- [ ] 详情 scope 为 project_work_report；首包只期待 create 动作。
- [ ] 验证空态、创建日志、错误/重试和快速切详情。

### Task 9: 发布与 E3

- [ ] 合并每个通过两遍审核的小提交。
- [ ] 构建并替换本机 server/nginx；MySQL/Redis/pgvector 身份不变。
- [ ] QA 只读确认六类可见/隐藏/跨租户数据和 `project:operation-log:query` 权限；业务动作账号与日志查看账号按真实角色能力分离，不为验收临时扩权。
- [ ] UI 用本机 Chrome/Playwright 执行六类详情中“操作日志面板”首屏、分页、operation-log 单请求故障/重试、刷新保留、快速切详情、未认证深链和 console；业务 page/get 只作为进入详情与回归前置，不把本任务扩成六个业务列表旧数据保留改造。合同详情确认只有 void，项目详情确认只有项目动作+绑定类，工作汇报确认只有 create。
- [ ] QA 后置查询无业务修改、退出并停用临时租户；所有证据分层记录 HTTP/CommonResult/DOM，不输出 token。
