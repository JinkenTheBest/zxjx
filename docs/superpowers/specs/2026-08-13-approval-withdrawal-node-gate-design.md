# 审批首节点后不可撤回设计

**状态：** 已获产品确认
**适用任务：** `BE-P2-001`
**权威基线：** `0c10fa66bc88b3cf72e9bdd2629b35c2878856c6`

## 1. 目标

为真正进入 Flowable 审批流的业务申请建立确定、可持久化、可并发验证的撤回/取消边界：

- 草稿、待提交申请允许取消。
- 已提交但尚未完成任何一个真实审批用户节点时，允许撤回。
- 任意一个真实审批用户节点完成后，永久禁止撤回或取消；退回、驳回、重新提交、流程结束和历史清理都不得重新放开。

首包只实现计划审批。费用申请和领料申请后续各自独立实施，因为当前两者没有面向申请人的撤回入口。合同作废、技术准备作废、工序派工撤回、外协订单取消和项目主状态取消属于本地生命周期，不纳入本规则。

## 2. 状态与动作矩阵

| 业务状态 | 首节点标记 | 允许动作 | 目标状态 | BPM 行为 |
|---|---:|---|---|---|
| `DRAFT` | 空 | 取消 | `CANCELED` | 不调用 BPM |
| `SUBMITTED` | 空 | 撤回 | `WITHDRAWN` | 有 processInstanceId 时取消流程；缺失时显性报数据状态错误 |
| `PROCESSING` | 空 | 撤回 | `WITHDRAWN` | 取消当前流程实例 |
| 任意状态 | 非空 | 不允许 | 不变 | 不调用 BPM |
| `APPROVED/CONFIRMED/REJECTED/WITHDRAWN/CANCELED/SUPERSEDED/VOIDED` | 任意 | 不允许 | 不变 | 不调用 BPM |

`StartUserNode` 是申请人发起节点，不计入“经过审批节点”。只有非发起节点的 UserTask 完成，才设置不可逆首节点标记。这里的节点类型和排除规则固定为：

- 只处理 Flowable `TASK_COMPLETED` 对应的 UserTask；ServiceTask、自动活动、边界事件和其它非 Task 活动不属于审批用户节点。
- 只按 `taskDefinitionKey == StartUserNode` 排除发起人节点；`skipStartUserNode` 变量只能影响该固定发起节点，不能让其它普通 UserTask 被误排除。
- 普通 UserTask 无论由人工、自动通过策略还是系统用户完成，均表示已经经过该审批节点，必须写入首节点标记。

## 3. 持久事实

在 `project_plan_approval` 增加三个可空字段：

- `first_node_completed_at`：首次真实审批用户节点完成时间。
- `first_node_task_id`：首次完成任务 ID。
- `first_node_definition_key`：首次完成节点定义 key。

字段只允许从空变为非空，永不清空或覆盖。流程历史仅可用于诊断或一次性回填，不作为运行时唯一判定来源。新版本计划使用新业务行，旧版本标记保持不变。

## 4. 任务完成事件

BPM 模块提供通用同步领域事件 `BpmTaskCompletedEvent`，至少携带：

- processInstanceId
- processDefinitionId / processDefinitionKey
- taskId
- taskDefinitionKey
- tenantId
- completedAt

事件传播路径固定为：事务中的 `BpmTaskServiceImpl.approveTask` 调用 `taskService.complete`，Flowable 在同一命令中同步触发 `TASK_COMPLETED`，`BpmTaskEventListener` 再同步调用 `BpmTaskServiceImpl.processTaskCompleted`。通用事件必须在 `processTaskCompleted` 查询运行中 `ProcessInstance` 和任何提前返回之前，直接从 `Task` 的 processInstanceId、processDefinitionId、taskId、taskDefinitionKey、tenantId 以及 processDefinitionId 对应的流程定义构造并发布；这样最后节点已经让运行中实例消失时仍不会漏发。

该路径不做异步队列、`@Async`、`AFTER_COMMIT` 或 `REQUIRES_NEW`。Flowable 6.8.1 的 `AbstractFlowableEngineEventListener.isFailOnException()` 实际返回 `true`；实现不得 catch 后吞掉 Spring 事件监听器异常，发布或项目监听失败必须沿 `TASK_COMPLETED` 回调抛回 `taskService.complete`。既有 task-after HTTP 通知在通用事件之后执行，并只在运行中实例和流程定义仍可取得时保持原行为。`completedAt` 使用事件同步发布时的服务端时间，不从可被清理的历史表反查。

项目模块监听事件后：

1. 精确排除 `StartUserNode`，其它普通 UserTask 不读取 `skipStartUserNode` 作为排除条件。
2. 复用 `ProjectApplicationProcessConfigService.matchesPlanApprovalProcessKey`，同时支持默认和动态计划流程 key。
3. 在事件 tenantId 上下文中按 tenantId + processInstanceId 锁定计划审批业务行，并再次校验业务行 tenantId 与事件一致。
4. 业务行不存在、流程归属不匹配、已撤回/取消/终态或跨租户时安全忽略且零写入，不泄露对象存在性。
5. 标记为空时写入首次节点事实；非空时幂等返回，不覆盖原值。

## 5. 并发与事务

撤回/取消和节点完成必须锁定同一条计划审批业务行：

- 节点完成先获得锁：写入首节点标记；后续撤回读取非空标记并拒绝。
- 撤回先获得锁：在标记为空时调用 BPM 取消并更新业务状态；节点完成不能在已撤回业务上重新写成有效审批事实。
- BPM 取消失败：业务状态、标记和成功操作日志全部回滚。
- BPM 取消已经成功、但后续业务状态或操作日志写入失败时，Flowable 取消也必须随外层事务回滚；节点完成事件写 marker 后任一监听器失败时，Flowable task complete 与 marker 也必须一起回滚。
- 非法状态、首节点已完成、空原因、重复操作、跨租户或无权限：业务表和操作日志零副作用。

上述原子性是集成门禁，不是根据“同一个 JVM”作出的假设：BPM、project 与 Flowable 必须实际使用同一 DataSource/`PlatformTransactionManager`，内部 BPM API 和同步监听器必须加入调用方事务。隔离 MySQL + 真实 Spring/Flowable 集成测试必须分别制造“事件监听器失败”和“BPM 取消后业务日志失败”，并证明 Flowable runtime/history、计划 marker、业务状态和成功日志全部回到调用前状态。若测试证明事务管理器或传播边界不同，首包停止集成并回到产品裁决，不得用 Mockito 结果、静默补偿或部分成功替代该契约。

## 6. API 与错误语义

- 保留现有计划审批 `/withdraw`，仅处理 `SUBMITTED/PROCESSING` 且首节点标记为空的申请。
- 增加计划审批 `/cancel`，仅处理 `DRAFT`，原因必填，目标状态为 `CANCELED`。
- 首节点已完成使用稳定业务错误，例如 `PLAN_APPROVAL_NODE_ALREADY_PROCESSED`；HTTP 传输层沿用项目 CommonResult 约定，业务语义对应冲突（409）。
- 其它非法状态沿用明确的状态前置错误；不能把“已过节点”和普通状态错误混为同一不可诊断结果。

## 7. 操作日志

- 草稿取消写 `plan_cancel` / `取消计划审批`。
- 流程撤回保留 `plan_withdraw` / `撤回计划审批`。
- 日志只在业务状态变更和 BPM 操作均成功后写入。
- 拒绝路径与回滚路径不得产生成功日志。

## 8. 分包顺序

1. `BE-P2-001-R2-A`：BPM 通用 task-completed 同步事件及行为测试。
2. `BE-P2-001-DB-R1`：fresh schema、幂等升级和隔离 MySQL 验证。
3. `BE-P2-001-R2-B`：计划审批 marker、监听器、取消/撤回状态机及单元/事务测试。
4. `BE-P2-001-PC-R1`：计划审批页面草稿“取消”和未过节点“撤回”交互；排在当前 `UI-P1-004` PC 包验收之后。
5. 发布后真实 HTTP/UI E3；费用和领料分别在新小包中复用同一规则，不与计划首包混改。

## 9. 验收

- 单元：草稿取消；提交/处理中未过节点撤回；StartUserNode 不标记；普通 UserTask 即使自动通过仍标记；非 Task 活动忽略；动态流程 key 与 tenant mismatch；首个真实节点 set-once；后续节点不覆盖；终态、重复、空原因稳定拒绝；拒绝路径零副作用。
- MySQL/真实 Spring/Flowable 事务：节点完成与撤回并发两种锁顺序；并行节点只写一次；事件监听器失败同时回滚 task complete 与 marker；BPM cancel 后业务/日志失败同时回滚 Flowable 与业务；历史清理后仍拒绝；旧版本不重置；迁移双轮幂等。
- HTTP/UI：真实租户和权限；取消/撤回成功与错误体；流程任务、业务状态和操作日志后置查询；首节点完成后按钮及后端均拒绝；不得用 MockMvc、静态源码或 mock Flowable 冒充 E3。
