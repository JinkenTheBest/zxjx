# Project-Level Acceptance Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Make acceptance applications and quality acceptance project-level, with application creation and quality processing controlled by separate menu permissions and no process-task binding.

**Architecture:** Replace the application command key from `processTaskId` to `projectId`, keep legacy nullable process-task columns for old rows, and move eligibility checks to project state/capacity. PC and H5 submit project IDs only; H5 process pages retain all process behavior except the incorrectly coupled acceptance button and eligibility request.

**Tech Stack:** Java 8, Spring Boot, MyBatis-Plus, JUnit 5/Mockito, MySQL 8, Vue 3, TypeScript, Element Plus, Vant, Vitest/Node contract tests.

---

### Task 1: Lock the backend project-level command and permission contract

**Files:**
- Modify: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/quality/ProjectAcceptanceApplicationServiceImplTest.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/quality/ProjectAcceptanceServiceImplTest.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/controller/admin/quality/ProjectAcceptanceApplicationControllerTest.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/quality/vo/ProjectAcceptanceApplicationCreateReqVO.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/quality/ProjectAcceptanceApplicationController.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/quality/ProjectAcceptanceApplicationServiceImpl.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/quality/ProjectAcceptanceService.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/quality/ProjectAcceptanceServiceImpl.java`

- [ ] **Step 1: Write failing application-service tests**

Add tests that build a request with `projectId=100L` and no process task, stub project-level eligibility, and assert the inserted row has `projectId=100L`, `processTaskId=null`, and `applicantUserId` equal to the current user. Add a second test proving a non-owner user is not queried through `selectByIdAndOwnerUserId`.

```java
request.setProjectId(100L);
request.setBatchQty(BigDecimal.ONE);
when(acceptanceService.isAcceptanceEntryEligible(100L)).thenReturn(true);

assertEquals(301L, service.createApplication(30L, request));
verify(applicationMapper).insert(argThat(row ->
        Long.valueOf(100L).equals(row.getProjectId())
                && row.getProcessTaskId() == null
                && Long.valueOf(30L).equals(row.getApplicantUserId())));
verifyNoInteractions(processTaskMapper);
```

- [ ] **Step 2: Write failing controller permission tests**

Assert `/create` and `/submit` require `project:acceptance-application:create`, while `/process` requires `project:acceptance-record:create`. The process test must return 403 when only `project:acceptance-application:update` exists.

```java
when(permissionApi.hasAnyPermissions(30L, "project:acceptance-record:create")).thenReturn(true);
mockMvc.perform(post("/project/acceptance-application/process")
        .contentType(APPLICATION_JSON).content(processJson))
        .andExpect(status().isOk());
```

- [ ] **Step 3: Run the focused tests and verify RED**

Run:

```powershell
mvn -pl yudao-module-project/yudao-module-project-biz -Dtest=ProjectAcceptanceApplicationServiceImplTest,ProjectAcceptanceServiceImplTest,ProjectAcceptanceApplicationControllerTest test
```

Expected: compilation or assertion failures because `projectId` is absent from the request and eligibility still accepts user/task IDs.

- [ ] **Step 4: Implement the project-level backend contract**

Change the request to require `projectId`, construct new application rows with `processTaskId=null`, and change eligibility signatures to project-level:

```java
boolean isAcceptanceEntryEligible(Long projectId);
boolean isReinspectionEntryEligible(Long projectId, Long reworkId, Long sourceAcceptanceId);
```

Eligibility must load the project, require `pending_acceptance` plus pending/partial acceptance progress, confirm the final process is finished, and require positive remaining capacity. It must not query task ownership. Reinspection additionally validates source acceptance and rework against the same project.

Change Controller permissions:

```java
@PreAuthorize("@ss.hasPermission('project:acceptance-application:create')") // create + submit
@PreAuthorize("@ss.hasPermission('project:acceptance-record:create')")     // process
```

- [ ] **Step 5: Run focused tests and verify GREEN**

Run the command from Step 3. Expected: all selected tests pass; if unrelated legacy test compilation blocks execution, record the exact compiler failures and run `mvn -pl ... -Dmaven.test.skip=true package` only after the changed test sources compile independently.

### Task 2: Make the legacy process-task column nullable without rewriting history

**Files:**
- Create: `db/project_acceptance_application_project_level_migration_20260902.sql`
- Modify: `db/project_database_migrations.sql`
- Modify: `db/schema.sql`

- [ ] **Step 1: Add a schema contract check**

Use a read-only query before migration:

```sql
SELECT IS_NULLABLE
FROM information_schema.COLUMNS
WHERE TABLE_SCHEMA = DATABASE()
  AND TABLE_NAME = 'project_acceptance_application'
  AND COLUMN_NAME = 'process_task_id';
```

Expected current value: `NO`.

- [ ] **Step 2: Add an idempotent migration**

Create a procedure that only alters the column when it is currently non-nullable:

```sql
ALTER TABLE project_acceptance_application
  MODIFY COLUMN process_task_id BIGINT NULL COMMENT '历史工序 ID（新申请不再绑定）';
```

Wire the file into `project_database_migrations.sql`, update the canonical schema to `BIGINT NULL`, and drop the temporary procedure at the end.

- [ ] **Step 3: Apply and verify the migration on the local MySQL container**

Run the migration through the existing project migration entry, then rerun the information-schema query. Expected: `YES`; existing row counts and existing non-null values are unchanged.

### Task 3: Convert the PC acceptance application page to project-only

**Files:**
- Modify: `yudao-ui/yudao-ui-admin-vue3/tests/project/o7-pc-acceptance-application.test.mjs`
- Modify: `yudao-ui/yudao-ui-admin-vue3/tests/project/mat062-acceptance-application-gated-flow.test.mjs`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/api/project/quality/acceptanceApplication/index.ts`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue`

- [ ] **Step 1: Write failing PC tests**

Assert the create form contains `form-projectId`, does not contain `form-processTaskId`, does not call the process-task page API, and sends:

```js
{
  projectId: LARGE_PROJECT_ID,
  requestId: state.requestId,
  batchQty: '20'
}
```

Assert a user with application-create permission can submit their own draft and a user without `project:acceptance-record:create` cannot see the process button.

- [ ] **Step 2: Run PC tests and verify RED**

Run:

```powershell
node --test yudao-ui/yudao-ui-admin-vue3/tests/project/mat062-acceptance-application-gated-flow.test.mjs yudao-ui/yudao-ui-admin-vue3/tests/project/o7-pc-acceptance-application.test.mjs
```

Expected: failures showing the process-task selector/call/payload and old update permission still exist.

- [ ] **Step 3: Implement the PC project-only form**

Change the API request type to:

```ts
export interface ProjectAcceptanceApplicationCreateReqVO {
  projectId: string
  requestId?: string
  batchQty: string
  // source/rework/attachments/custom fields remain unchanged
}
```

Remove process-task imports, option state, loading methods, form validation, filter and visible column from the acceptance-application page. Keep project selection, quantities, attachments, custom fields, initial/reinspection fields, history, and process dialogs. Gate create/submit with application-create and processing with acceptance-record-create.

- [ ] **Step 4: Run PC tests and verify GREEN**

Run the command from Step 2 and request the Vite module from `http://127.0.0.1:5173`. Expected: all selected tests pass and the module returns HTTP 200 JavaScript.

### Task 4: Convert H5 acceptance to project-only and remove only the coupled process action

**Files:**
- Modify: `mobile-h5/tests/acceptanceApplicationPage.test.ts`
- Modify: `mobile-h5/tests/processAndWorkReportPages.test.ts`
- Modify: `mobile-h5/tests/revisedFlowApi.test.ts`
- Modify: `mobile-h5/src/api/mobileAcceptance.ts`
- Modify: `mobile-h5/src/views/AcceptanceApplicationPage.vue`
- Modify: `mobile-h5/src/views/ProcessDetailPage.vue`
- Modify: `mobile-h5/src/views/BatchAcceptancePage.vue`

- [ ] **Step 1: Write failing H5 tests**

Assert the application form uses a project selector, sends `projectId` without `processTaskId`, and uses application-create permission for both save/submit. Assert process detail contains no “申请验收” button, makes no eligibility request, and still exposes start/pause/resume/finish/report actions under their existing conditions.

- [ ] **Step 2: Run H5 tests and verify RED**

Run:

```powershell
npm --prefix mobile-h5 test -- --run tests/acceptanceApplicationPage.test.ts tests/processAndWorkReportPages.test.ts tests/revisedFlowApi.test.ts
```

Expected: failures for old task loading, task payload, task-route query, and acceptance button.

- [ ] **Step 3: Implement the H5 project-only flow**

Change `AcceptanceApplicationCreateReq` to require `projectId`. Replace eligible-task loading with the existing H5 project selector/option source, remove task eligibility state and requests, and submit the selected project ID. Reinspection derives/validates the project through its source/rework context.

In `ProcessDetailPage.vue`, remove only:

```vue
<van-button v-if="acceptanceEntryEligible">申请验收</van-button>
```

plus its eligibility imports/state/load/retry/navigation. Do not alter process detail loading, task state actions, reporting, handover, layout, or process filters. Change the old batch redirect to drop `processTaskId`.

- [ ] **Step 4: Run H5 tests and verify GREEN**

Run the command from Step 2 and request affected modules from `http://127.0.0.1:5175`. Expected: all selected tests pass and all affected modules return HTTP 200 JavaScript.

### Task 5: Cross-layer verification and runtime update

**Files:**
- Modify: `docs/MANUAL_ACCEPTANCE_TASKS.md`
- Modify: `.planning/mat047-049-approval-cost/task_plan.md`
- Modify: `.planning/mat047-049-approval-cost/progress.md`

- [ ] **Step 1: Run static consistency scans**

Run searches proving no new create payload or acceptance form requires `processTaskId`, while legacy response fields remain optional for history. Run `git diff --check` for all changed files.

- [ ] **Step 2: Run backend compilation/package verification**

Run focused Java tests first. If the repository's already recorded unrelated old-signature test compilation failures remain, capture them verbatim and run the established skip-test package command; do not claim Java tests passed.

- [ ] **Step 3: Update the local backend service**

Build the existing `yudao-server` image and replace only that container through the approved Docker Compose workflow. Do not restart or recreate MySQL, Redis, or pgvector. Poll `http://127.0.0.1:48080/actuator/health` until it returns HTTP 200 with `UP`.

- [ ] **Step 4: Perform non-destructive API verification**

Verify permission metadata and read-only project/application endpoints. Do not create, submit, process, rework, inbound, delete, or mutate business records on behalf of the user. Leave the real `zxjx` create/submit and quality-role processing path for manual acceptance.

- [ ] **Step 5: Record evidence and status**

Update MAT-062 with exact tests, compilation, migration, Vite module and health evidence. Mark `待手验` only when code, schema and current runtime all match; otherwise keep `实施中` with the precise blocker.
