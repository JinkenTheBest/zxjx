# Approval Withdrawal Node Gate Implementation Plan

> **For Codex:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task.

**Goal:** 让计划审批在首个真实审批用户节点完成后永久不可撤回，同时支持草稿取消和未过节点撤回，并为费用/领料后续包提供通用 BPM task-completed 事件。

**Architecture:** BPM 模块同步发布不依赖运行中流程实例的 `BpmTaskCompletedEvent`；项目模块按 processInstanceId 锁定计划审批行并 set-once 写首节点事实。取消、撤回和节点完成共享业务行锁；数据库列由独立环境包幂等升级。首包只覆盖计划审批，不改其它本地生命周期。

**Tech Stack:** Java 8, Spring ApplicationEvent, Flowable, MyBatis-Plus, MySQL 8.4, JUnit 5, Mockito, Vue 3, Node test runner.

---

## 约束

- 每个实施包最多 3 个生产文件；测试文件不计入该上限。
- 每包先返回协调审核并验收，固定责任会话不得跨过审核继续下一包。
- 所有测试直接使用本机宿主或本机 Docker；不以沙箱/O13 结果作为证据。
- 不触碰 `ProjectAiAnalysisServiceImpl`、合同/技术/工序/外协/项目本地取消规则或用户未跟踪 `.vite/`。
- 同步事件和 BPM API 不得使用 `@Async`、`AFTER_COMMIT`、`REQUIRES_NEW` 或 catch-and-continue；共享事务必须由真实 Spring/Flowable/MySQL 测试证明，不以模块同进程或 Mockito 推断。

### Task 1: 发布通用同步任务完成事件（`BE-P2-001-R2-A`）

**Files:**
- Create: `yudao-module-bpm/src/main/java/cn/iocoder/yudao/module/bpm/api/event/BpmTaskCompletedEvent.java`
- Modify: `yudao-module-bpm/src/main/java/cn/iocoder/yudao/module/bpm/service/task/BpmTaskServiceImpl.java`
- Test: `yudao-module-bpm/src/test/java/cn/iocoder/yudao/module/bpm/service/task/BpmTaskCompletedEventTest.java`

- [ ] **Step 1: 写事件行为 RED**

覆盖普通 UserTask、`StartUserNode`、运行中实例已结束/查询为空三种情况；断言事件仍从 `Task` 字段构造并同步发布，且既有 task-after HTTP 通知在可取得流程实例时保持。另断言 `BpmTaskEventListener.isFailOnException()` 为 true，Spring 同步 listener 抛出的异常从 `processTaskCompleted` 原样向调用方传播。

```java
assertEquals("process-1", event.getProcessInstanceId());
assertEquals("task-1", event.getTaskId());
assertEquals("ApproveNode_1", event.getTaskDefinitionKey());
assertEquals("tenant-1", event.getTenantId());
verify(applicationEventPublisher).publishEvent(isA(BpmTaskCompletedEvent.class));
```

运行：

```powershell
docker compose -f script/docker/docker-compose.dev.yml --profile tools run --rm -T maven mvn -o -pl :yudao-module-bpm '-Dtest=BpmTaskCompletedEventTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
```

预期：因事件类/发布逻辑不存在而 RED。

- [ ] **Step 2: 实现最小事件**

事件字段固定为 processInstanceId、processDefinitionId、processDefinitionKey、taskId、taskDefinitionKey、tenantId、completedAt。`TASK_COMPLETED -> BpmTaskEventListener -> processTaskCompleted` 保持 Flowable 同步调用；进入 `processTaskCompleted` 后先从 `Task` 构造并同步 `publishEvent`，再查询 runtime instance 并执行既有后置通知，不能因最后节点使 runtime instance 消失而漏发事件。processDefinitionKey 通过 task.processDefinitionId 的定义查询获得，查不到时显性抛错，不静默成功；事件异常不得 catch。

```java
BpmTaskCompletedEvent event = new BpmTaskCompletedEvent(this)
        .setProcessInstanceId(task.getProcessInstanceId())
        .setProcessDefinitionId(task.getProcessDefinitionId())
        .setProcessDefinitionKey(processDefinition.getKey())
        .setTaskId(task.getId())
        .setTaskDefinitionKey(task.getTaskDefinitionKey())
        .setTenantId(task.getTenantId())
        .setCompletedAt(LocalDateTime.now());
applicationEventPublisher.publishEvent(event);
```

- [ ] **Step 3: GREEN 与回归**

运行目标测试、BPM task/listener 相关测试及 bpm 模块 compile；检查事件异常未被 catch 吞掉。该包只证明同步传播形状；Flowable + project 共同回滚在 Task 5 的真实事务 IT 闭环前不得宣称原子性通过。

- [ ] **Step 4: 提交**

```powershell
git add yudao-module-bpm/src/main/java/cn/iocoder/yudao/module/bpm/api/event/BpmTaskCompletedEvent.java yudao-module-bpm/src/main/java/cn/iocoder/yudao/module/bpm/service/task/BpmTaskServiceImpl.java yudao-module-bpm/src/test/java/cn/iocoder/yudao/module/bpm/service/task/BpmTaskCompletedEventTest.java
git commit -m "feat(bpm): publish completed task event"
```

### Task 2: 增加计划审批首节点列与幂等升级（`BE-P2-001-DB-R1`，与 Task 1 并行）

**Files:**
- Modify: `db/schema.sql`
- Create: `db/project_plan_approval_node_gate_migration_20260813.sql`
- Modify: `db/project_database_migrations.sql`
- Modify: `script/docker/Invoke-ProjectDatabase.ps1`
- Modify: `script/docker/docker-compose.yml`
- Modify: `script/docker/docker-compose.dev.yml`
- Test: `script/docker/tests/DatabaseUpgradeIntegration.Tests.ps1`
- Test: `script/docker/tests/DatabaseEntryContract.Tests.ps1`

- [ ] **Step 1: 写 fresh/upgrade/RED 门禁**

断言三列可空、双轮幂等、不兼容同名列 fail-loud、缺表/非 InnoDB 原始 SQLSTATE 传播、procedure/lock 清理为 0。

```sql
first_node_completed_at datetime NULL,
first_node_task_id varchar(64) NULL,
first_node_definition_key varchar(255) NULL
```

- [ ] **Step 2: 实现精确迁移**

沿用现有兼容迁移的 InnoDB/base-table/GET_LOCK/handler/RESIGNAL/CALL/DROP 模式；逐列校验兼容形状，不能用手工共享 ALTER 或 Java 绕过。

同时把新迁移显式接入正式入口：`Invoke-ProjectDatabase.ps1` 的复制/有序迁移/清理清单，以及两份 Compose 的只读挂载、pre-seed 执行顺序和失败清理。缺少任一接线都必须由契约测试 fail-loud，不能只让聚合 SQL 在隔离手工路径可用。

- [ ] **Step 3: 本机隔离 MySQL 验证**

运行 EntryContract、两份 Compose config、fresh/upgrade/clean/并发/锁竞争/不兼容场景；每场景精确命名容器和卷并清理为 0。不得执行共享 Upgrade。

- [ ] **Step 4: 提交**

只暂存上述数据库入口、正式接线和测试文件，单一提交返回协调审核。

### Task 3: 计划审批 set-once marker 服务（`BE-P2-001-R2-B`）

**Files:**
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/dal/dataobject/plan/ProjectPlanApprovalDO.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/plan/ProjectPlanApprovalService.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/plan/ProjectPlanApprovalServiceImpl.java`
- Test: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/plan/ProjectPlanApprovalServiceImplTest.java`

- [ ] **Step 1: 写 RED**

按 processInstanceId 锁行并 set-once；未知 processInstanceId 零写入；第二节点不得覆盖首节点字段；已退出 PROCESSING/SUBMITTED 的业务行不接受迟到节点事实。

- [ ] **Step 2: 实现领域方法**

新增 `markFirstApprovalNodeCompleted(processInstanceId, taskId, taskDefinitionKey, completedAt)`。方法使用 `selectByProcessInstanceIdForUpdate`，只在标记为空且业务仍为可审批状态时写三字段；已有标记幂等返回且不覆盖。

- [ ] **Step 3: 运行定向测试与 compile**

确保锁查询、单行更新和 set-once 行为真实可观察。

### Task 4: 计划审批 task-completed 监听器（`BE-P2-001-R2-C`）

**Files:**
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/approval/ProjectPlanApprovalTaskCompletedEventListener.java`
- Test: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/approval/ProjectPlanApprovalTaskCompletedEventListenerTest.java`

- [ ] **Step 1: RED**：普通计划流程 + 普通用户节点调用 marker service；`StartUserNode`、其它流程 key 不调用；普通 UserTask 自动通过仍调用；非 Task 活动无事件；动态配置的计划流程 key 同样匹配；tenant mismatch 和终态零写入。
- [ ] **Step 2: 实现同步 `ApplicationListener<BpmTaskCompletedEvent>`**，沿用 `ProjectApplicationProcessConfigService` 流程 key 规则；只按 taskDefinitionKey 精确排除 `StartUserNode`，不使用 `skipStartUserNode` 排除其它节点；tenantId + processInstanceId 锁行并校验租户；不得使用 `AFTER_COMMIT` 或 catch 后吞错。
- [ ] **Step 3: 监听器测试 + project-biz compile**，证明事件异常向发布方传播；Mockito 结果不计跨 Flowable/project 事务通过。

### Task 5: 计划审批取消/撤回领域状态机（`BE-P2-001-R2-D`）

**Files:**
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/plan/ProjectPlanApprovalServiceImpl.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/plan/ProjectPlanApprovalService.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/enums/ErrorCodeConstants.java`
- Test: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/plan/ProjectPlanApprovalServiceImplTest.java`

- [ ] **Step 1: RED 覆盖状态矩阵与副作用**

```java
assertServiceException(() -> service.withdrawPlanApproval(userId, deptId, id, "撤回"),
        PLAN_APPROVAL_NODE_ALREADY_PROCESSED);
verifyNoInteractions(processInstanceApi, projectOperationLogService);
```

覆盖 DRAFT cancel、PROCESSING marker 空 withdraw、marker 非空拒绝、终态/重复/空原因、BPM cancel 失败回滚。

- [ ] **Step 2: 最小实现**

`cancelPlanApproval` 只接受 DRAFT 并写 CANCELED/plan_cancel；`withdrawPlanApproval` 只接受 SUBMITTED/PROCESSING、marker 为空且 processInstanceId 有效，并在 BPM 取消成功后写 WITHDRAWN/plan_withdraw。

- [ ] **Step 3: 定向、事务与 MySQL 并发**

补专属隔离 MySQL + 真实 Spring/Flowable IT：

1. 节点完成与撤回两种抢锁顺序，断言仅一个合法结果、首节点 set-once、失败路径零日志；
2. 普通 UserTask 完成后让同步项目 listener 抛错，断言 Flowable task/流程推进与 project marker 同时回滚；
3. BPM cancel 成功后故意让业务状态或 operation-log insert 失败，断言 Flowable runtime/task、计划状态、marker、成功日志全部回到调用前；
4. 启动时核对 Flowable 与 project 使用同一 DataSource/`PlatformTransactionManager`，且内部调用没有 `REQUIRES_NEW`。任一原子回滚断言失败即停止集成，不改成静默补偿。

随后 project-biz compile。

### Task 6: 暴露草稿取消 Controller（`BE-P2-001-R2-E`）

**Files:**
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/plan/ProjectPlanApprovalController.java`
- Test: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/controller/admin/plan/ProjectPlanApprovalControllerTest.java`

- [ ] **Step 1: RED**：`/cancel` 委托 login user/dept/id/reason；权限沿用 `project:plan-approval:update`；缺 reason 校验失败。
- [ ] **Step 2: 增加最小 endpoint**，Controller 不重复状态机。
- [ ] **Step 3: Controller tests + project-biz compile**。

### Task 7: PC 计划审批动作（`BE-P2-001-PC-R1`）

**Files:**
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/api/project/planApproval/index.ts`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/index.vue`
- Test: `yudao-ui/yudao-ui-admin-vue3/tests/project/o7-pc-plan-approval.test.mjs`

- [ ] **Step 1: 行为 RED**：草稿显示“取消”，处理中且未过节点显示“撤回”；已过节点后 UI 不宣称可操作，后端错误仍显性展示。
- [ ] **Step 2: 实现最小 API/按钮/确认原因**，防重复提交，失败保留详情。
- [ ] **Step 3: Node tests + PC build**，不得与 `UI-P1-004` 未验收写集并行修改同一 plan 页面。

### Task 8: 发布与 E3

- [ ] 合并经两遍审核且已通过上述真实共享事务门禁的代码和 DB 提交；只有同步发布 Mockito 证据时禁止集成状态机包。
- [ ] 环境岗位执行共享 Upgrade 双轮；只重建必要 server/nginx，数据容器身份不变。
- [ ] QA 创建/复用独立计划数据；UI 在真实页面验证草稿取消、无节点撤回、首节点后拒绝、重复/错误反馈和日志；QA 后置查询业务状态、流程任务与日志并清理。
