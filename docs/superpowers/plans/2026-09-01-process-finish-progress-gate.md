# 工序完成进度门禁 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 工序进度未达到 100% 时，H5 和后端都禁止完成工序。

**Architecture:** 后端领域服务承担最终状态门禁，H5 详情页提供同步的禁用状态和解释。复用现有 `progressPercent` 与 `FINISHED_PROGRESS`，不引入新字段或新流程。

**Tech Stack:** Java 8、Spring Boot、JUnit 5、Vue 3、TypeScript、Vitest、Vant

---

### Task 1: 后端完成门禁

**Files:**
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/enums/ErrorCodeConstants.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/process/ProjectProcessTaskServiceImpl.java`
- Test: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/process/ProjectProcessTaskServiceImplTest.java`

- [ ] **Step 1: 写入失败回归**

新增 `testFinishProcessTask_rejectsIncompleteProgressWithoutMutation`，构造 `in_progress`、`progressPercent=99` 的负责人任务，断言返回 `PROCESS_TASK_PROGRESS_INCOMPLETE`，且不查询下一任务、不创建交接、不更新任务或写操作日志。

- [ ] **Step 2: 运行测试确认 RED**

运行项目工序服务定向测试；预期因错误码和进度校验尚不存在而失败。

- [ ] **Step 3: 最小实现**

增加错误码 `1_050_100_220`，并在 `finishProcessTask` 状态校验后增加：

```java
if (task.getProgressPercent() == null || task.getProgressPercent().compareTo(FINISHED_PROGRESS) < 0) {
    throw exception(PROCESS_TASK_PROGRESS_INCOMPLETE);
}
```

- [ ] **Step 4: 运行定向测试确认 GREEN**

预期新增用例通过；如仓库旧测试源导致模块测试无法编译，必须显式记录，不得将打包成功替代测试通过。

### Task 2: H5 提前阻止与解释

**Files:**
- Modify: `mobile-h5/src/views/ProcessDetailPage.vue`
- Test: `mobile-h5/tests/processAndWorkReportPages.test.ts`

- [ ] **Step 1: 写入失败回归**

新增 25% 详情用例，断言“完成工序”按钮禁用、页面显示进度门禁说明，并且触发按钮不调用 `finishProcessTask`；把既有成功完成用例进度改为 100%。

- [ ] **Step 2: 运行 Vitest 定向用例确认 RED**

预期未满 100% 的按钮当前仍可用，回归失败。

- [ ] **Step 3: 最小实现**

增加 `canFinishTask` 计算值，完成按钮使用 `:disabled="actionLoading || !canFinishTask"`，并在操作区显示门禁说明；`finishTask` 再次检查进度并给出中文提示。

- [ ] **Step 4: 运行 Vitest 定向用例确认 GREEN**

预期进度门禁与 100% 完成两个定向用例全部通过。

### Task 3: 编译、运行服务与证据

**Files:**
- Modify: `docs/MANUAL_ACCEPTANCE_TASKS.md`
- Modify: `.planning/mat047-049-approval-cost/task_plan.md`

- [ ] **Step 1: 请求 5175 Vue 模块**

请求 `/src/views/ProcessDetailPage.vue`，预期 HTTP 200 `text/javascript`。

- [ ] **Step 2: 打包并更新后端服务**

在宿主跳过仓库失效旧测试完成主代码 package，重建并替换 `yudao-server`，不重启 MySQL、Redis 或 pgvector。

- [ ] **Step 3: 健康检查和差异检查**

预期 `http://127.0.0.1:48080/actuator/health` 返回 HTTP 200/UP，`git diff --check` 无错误。

