# My Done Process Uniqueness Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Make project “我的已办” return one row per process for the current user, display that user’s latest completed task result, and keep the row available for detail viewing while the process continues.

**Architecture:** Complete the existing BPM historical-task filter so each configured process type returns only its own tasks. In the project approval application service, fetch the current user’s completed candidates, select the latest task per `processInstanceId`, build business summaries once per unique process, then paginate the unique list. The PC page uses task `status` only on the done tab and keeps the current business status behavior on the todo tab and in detail.

**Tech Stack:** Java 8, Spring Boot 2.7, Flowable 6.8.1, JUnit 5/Mockito, Vue 3/TypeScript, Node test runner.

---

### Task 1: Lock BPM process-definition filtering with a regression test

**Files:**
- Create: `yudao-module-bpm/src/test/java/cn/iocoder/yudao/module/bpm/service/task/BpmTaskServiceImplDonePageTest.java`
- Modify: `yudao-module-bpm/src/main/java/cn/iocoder/yudao/module/bpm/service/task/BpmTaskServiceImpl.java:229-261`

- [ ] **Step 1: Write the failing test**

Create a Mockito unit test that builds `BpmTaskPageReqVO` with `processDefinitionKey = "project_cost_apply"`, invokes `getTaskDonePage(10L, reqVO)`, and verifies both `taskAssignee("10")` and `processDefinitionKey("project_cost_apply")` were applied to `HistoricTaskInstanceQuery`.

- [ ] **Step 2: Run the test to verify RED**

Run:

```powershell
docker compose -f script/docker/docker-compose.dev.yml --profile tools run --rm maven mvn -pl yudao-module-bpm -Dtest=BpmTaskServiceImplDonePageTest test
```

Expected: FAIL because the current historical query never calls `processDefinitionKey`.

- [ ] **Step 3: Implement the missing filter and internal unpaged support**

After the existing name filter, add the same process-definition-key condition already used by `getTaskTodoPage`:

```java
if (StrUtil.isNotEmpty(pageVO.getProcessDefinitionKey())) {
    taskQuery.processDefinitionKey(pageVO.getProcessDefinitionKey());
}
```

Support `PageParam.PAGE_SIZE_NONE` only for internal callers by using `taskQuery.list()` instead of `listPage(...)`; normal controller paging remains unchanged.

- [ ] **Step 4: Run the focused test to verify GREEN**

Run the command from Step 2. Expected: PASS with zero failures.

### Task 2: Select the latest current-user task per process before paging

**Files:**
- Modify: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/approval/ProjectApprovalCenterServiceImplTest.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/approval/ProjectApprovalCenterServiceImpl.java:91-113`

- [ ] **Step 1: Write the failing uniqueness test**

Add a test where the BPM service returns two completed tasks assigned to the requested user with the same `processInstanceId`, different task IDs/end times, and different task statuses. Assert that the result has `total = 1`, contains one row, and keeps the task with the newest `endTime` and its status.

- [ ] **Step 2: Run the test to verify RED**

Run:

```powershell
docker compose -f script/docker/docker-compose.dev.yml --profile tools run --rm maven mvn -pl yudao-module-project/yudao-module-project-biz -am -Dtest=ProjectApprovalCenterServiceImplTest -Dsurefire.failIfNoSpecifiedTests=false test
```

Expected: FAIL because the current service returns one row per historic task and sums raw task totals.

- [ ] **Step 3: Implement deterministic process-level selection**

Use a `Map<String, HistoricTaskInstance>` keyed by `processInstanceId`. Merge candidates by newest `endTime`, then newest `createTime`, then stable task ID ordering. Build `ProjectApprovalTaskRespVO` only after selection, and call the existing business summary lookup once per unique process.

For done queries, request `PageParam.PAGE_SIZE_NONE` from each configured process type so uniqueness and `total` are calculated before final page slicing. Keep todo paging unchanged.

- [ ] **Step 4: Sort and paginate unique rows**

Sort done rows by `endTime` descending with deterministic fallbacks, slice using the requested `pageNo/pageSize`, and return `total = unique valid process count`.

- [ ] **Step 5: Run the project approval service test to verify GREEN**

Run the command from Step 2. Expected: PASS with zero failures.

### Task 3: Show the current user’s task result on the done tab

**Files:**
- Modify: `yudao-ui/yudao-ui-admin-vue3/tests/project/projectApprovalCenterPc.test.mjs`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/approval/index.vue:54-57,349-365`

- [ ] **Step 1: Write the failing PC contract test**

Add assertions that the done-tab status branch reads `row.status`, maps task result `2` to `已通过` and `3` to `未通过`, while the todo branch continues to read `row.approvalStatus`. Also assert the existing `openDetail(row)` action remains available outside a todo-only condition.

- [ ] **Step 2: Run the PC contract test to verify RED**

Run:

```powershell
node --test yudao-ui/yudao-ui-admin-vue3/tests/project/projectApprovalCenterPc.test.mjs
```

Expected: FAIL because the table currently always renders `row.approvalStatus`.

- [ ] **Step 3: Implement the tab-specific status presentation**

Add a numeric task-status label/type mapping matching `BpmTaskStatusEnum`. In the status cell, use task `status` for `activeTab === 'done'`; otherwise keep the existing application status mapping. Do not conditionally hide the detail action.

- [ ] **Step 4: Run the PC contract test and type check**

Run:

```powershell
node --test yudao-ui/yudao-ui-admin-vue3/tests/project/projectApprovalCenterPc.test.mjs
pnpm --dir yudao-ui/yudao-ui-admin-vue3 exec vue-tsc --noEmit
```

Expected: both commands exit 0.

### Task 4: Verify scope and update MAT-010

**Files:**
- Modify: `docs/MANUAL_ACCEPTANCE_TASKS.md`

- [ ] **Step 1: Run focused backend and frontend verification**

Run the BPM test, the project approval service test, the PC contract test, and PC type check from Tasks 1-3. Expected: all exit 0 with no failed tests.

- [ ] **Step 2: Inspect only the MAT-010 diff**

Run:

```powershell
git diff --check
git diff -- yudao-module-bpm/src/main/java/cn/iocoder/yudao/module/bpm/service/task/BpmTaskServiceImpl.java yudao-module-bpm/src/test/java/cn/iocoder/yudao/module/bpm/service/task/BpmTaskServiceImplDonePageTest.java yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/approval/ProjectApprovalCenterServiceImpl.java yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/approval/ProjectApprovalCenterServiceImplTest.java yudao-ui/yudao-ui-admin-vue3/src/views/project/approval/index.vue yudao-ui/yudao-ui-admin-vue3/tests/project/projectApprovalCenterPc.test.mjs docs/MANUAL_ACCEPTANCE_TASKS.md
```

Expected: no whitespace errors and no unrelated source changes attributed to MAT-010.

- [ ] **Step 3: Update the manual acceptance task**

Set `MAT-010` to `已修复，待手验` and record the exact automated verification evidence. Do not claim deployed or manually verified unless those actions are actually completed.

