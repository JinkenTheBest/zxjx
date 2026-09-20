# Acceptance Rework Linkage Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Make acceptance project selection usable across the current tenant, replace raw reinspection IDs with linked options, give rework records readable names, and enforce whole-order rework quantities in both UI and backend.

**Architecture:** Reuse the existing tenant-only slim project option query for the PC `ProjectSelect`, and add an acceptance-application-specific reinspection option endpoint that exposes only pending-recheck records. Keep rework names derived from project name, source acceptance type, and rework number; enforce `fullRework` as a deterministic command rule before creating acceptance/rework records.

**Tech Stack:** Java 8, Spring Boot, MyBatis-Plus, JUnit 5/Mockito, Vue 3, TypeScript, Element Plus, Node test runner.

---

### Task 1: Make the acceptance project selector tenant-wide without changing archive data scope

**Files:**
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/api/project/base/index.ts`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/components/ProjectSelect/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue`
- Test: `yudao-ui/yudao-ui-admin-vue3/tests/project/o7-pc-acceptance-application.test.mjs`
- Test: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/quality/ProjectAcceptanceServiceImplTest.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/quality/ProjectAcceptanceServiceImpl.java`

- [ ] **Step 1: Write failing selector and service tests**

Assert the acceptance page passes `scope="tenant"` to both project selectors. In the Java service test, stub only `selectByIdForApplication` / `selectByIdForApplicationForUpdate` and prove eligibility and creation do not call the data-scoped project lookup.

```java
when(projectBaseMapper.selectByIdForApplication(PROJECT_ID)).thenReturn(project);
assertTrue(service.isAcceptanceEntryEligible(PROJECT_ID));
verify(projectBaseMapper, never()).selectById(PROJECT_ID);

when(projectBaseMapper.selectByIdForApplicationForUpdate(PROJECT_ID)).thenReturn(project);
service.createAcceptance(INSPECTOR_ID, request);
verify(projectBaseMapper, never()).selectByIdForUpdate(PROJECT_ID);
```

- [ ] **Step 2: Run the focused tests and verify RED**

Run:

```powershell
node --test yudao-ui/yudao-ui-admin-vue3/tests/project/o7-pc-acceptance-application.test.mjs
mvn -pl yudao-module-project/yudao-module-project-biz -Dtest=ProjectAcceptanceServiceImplTest test
```

Expected: the PC assertion fails because no tenant scope prop exists; the Java assertion fails because the service still calls `selectById` / `selectByIdForUpdate`.

- [ ] **Step 3: Add the tenant option source and application-specific project lookup**

Expose the already deployed slim option endpoint through the PC project API:

```ts
getTenantProjectOptionPage: async (params: ProjectBasePageReqVO) =>
  await request.get<PageResult<ProjectBaseVO[]>>({
    url: '/project/mobile/project-option/page',
    params
  })
```

Add `scope?: 'data' | 'tenant'` to `ProjectSelect`; keep `data` as the default and choose the loader in one place:

```ts
const getPage = async (params: ProjectBasePageReqVO) => {
  const loader = props.scope === 'tenant'
    ? ProjectBaseApi.getTenantProjectOptionPage
    : ProjectBaseApi.getProjectPage
  const page = await loader({ pageNo: 1, pageSize: 20, ...params })
  return page.list ?? []
}
```

For tenant scope, resolve a selected ID through the same option endpoint instead of `/project/base/get`. Set `scope="tenant"` on the acceptance query and create selectors only.

Change acceptance service project reads to:

```java
projectBaseMapper.selectByIdForApplication(projectId);
projectBaseMapper.selectByIdForApplicationForUpdate(projectId);
```

The existing tenant filter and application permission remain mandatory; no other page changes scope.

- [ ] **Step 4: Run tests and verify GREEN**

Run the commands from Step 2. Expected: the focused PC test passes; the Java focused test passes or the repository's recorded unrelated test-source compilation blocker is reported verbatim.

### Task 2: Provide linked pending-reinspection options and readable rework names

**Files:**
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/quality/vo/ProjectAcceptanceReinspectionOptionRespVO.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/dal/mysql/quality/ProjectReworkRecordMapper.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/quality/ProjectReworkService.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/quality/ProjectReworkServiceImpl.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/quality/ProjectQualityResponseAssembler.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/quality/vo/ProjectReworkRespVO.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/quality/ProjectAcceptanceApplicationController.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/quality/ProjectReworkController.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/mobile/ProjectMobileReworkController.java`
- Test: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/controller/admin/quality/ProjectAcceptanceApplicationControllerTest.java`
- Test: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/quality/ProjectQualityResponseAssemblerTest.java`

- [ ] **Step 1: Write failing option and naming tests**

Assert `/project/acceptance-application/reinspection-option-list?projectId=100` requires `project:acceptance-application:create` and returns only pending-recheck rows. Assert both initial and reinspection source records produce the exact labels:

```java
assertEquals("测试项目1 · 初验返工 · RW-123-1", initial.getDisplayName());
assertEquals("测试项目1 · 复验返工 · RW-456-2", reinspection.getDisplayName());
```

- [ ] **Step 2: Run focused tests and verify RED**

Run:

```powershell
mvn -pl yudao-module-project/yudao-module-project-biz -Dtest=ProjectAcceptanceApplicationControllerTest,ProjectQualityResponseAssemblerTest test
```

Expected: compilation fails because the option endpoint/VO and display fields do not exist.

- [ ] **Step 3: Implement the pending-recheck query**

Add a mapper method whose data-permission ignore is scoped to this candidate query; tenant filtering remains active:

```java
default List<ProjectReworkRecordDO> selectPendingReinspectionOptions(Long projectId) {
    return DataPermissionUtils.executeIgnore(() -> selectList(new LambdaQueryWrapperX<ProjectReworkRecordDO>()
            .eq(ProjectReworkRecordDO::getProjectId, projectId)
            .eq(ProjectReworkRecordDO::getStatus, ProjectReworkStatusEnum.PENDING_RECHECK.getStatus())
            .orderByDesc(ProjectReworkRecordDO::getId)));
}
```

Expose it through `ProjectReworkService` and an application controller endpoint protected by create permission:

```java
@GetMapping("/reinspection-option-list")
@PreAuthorize("@ss.hasPermission('project:acceptance-application:create')")
public CommonResult<List<ProjectAcceptanceReinspectionOptionRespVO>> getReinspectionOptionList(
        @RequestParam("projectId") Long projectId) {
    List<ProjectReworkRecordDO> records = projectReworkService.getPendingReinspectionOptions(projectId);
    List<ProjectAcceptanceReinspectionOptionRespVO> responses = BeanUtils.toBean(
            records, ProjectAcceptanceReinspectionOptionRespVO.class);
    projectNameAssembler.fill(responses);
    qualityResponseAssembler.fillReinspectionOptions(responses);
    return success(responses);
}
```

The response contains `reworkId`, `reworkNo`, `sourceAcceptanceId`, `sourceAcceptanceNo`, `sourceAcceptanceType`, `projectId`, `projectName`, and `displayName`.

- [ ] **Step 4: Centralize the derived display name**

Extend the quality response assembler to load source acceptance records once and set:

```java
String kind = ProjectAcceptanceTypeEnum.REINSPECTION.getType().equals(source.getAcceptanceType())
        ? "复验返工" : "初验返工";
response.setSourceAcceptanceType(source.getAcceptanceType());
response.setDisplayName(response.getProjectName() + " · " + kind + " · " + response.getReworkNo());
```

Change PC/H5 rework controllers to fill project names before invoking the quality naming assembler. Do not persist the display name.

- [ ] **Step 5: Run focused tests and verify GREEN**

Run the command from Step 2. Expected: all selected tests pass or unrelated pre-existing test compilation failures are reported with no false pass claim.

### Task 3: Enforce whole-order rework quantities in the backend

**Files:**
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/quality/ProjectAcceptanceApplicationServiceImpl.java`
- Test: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/quality/ProjectAcceptanceApplicationServiceImplTest.java`

- [ ] **Step 1: Write a failing whole-order test**

Submit a processing request with `fullRework=true`, `batchQty=30`, and stale client quantities. Capture the request sent to `acceptanceService.createAcceptance` and the application update:

```java
request.setBatchQty(new BigDecimal("30"));
request.setQualifiedQty(new BigDecimal("12"));
request.setUnqualifiedQty(new BigDecimal("18"));
request.setFullRework(true);

assertEquals(0, created.getQualifiedQty().compareTo(BigDecimal.ZERO));
assertEquals(0, created.getUnqualifiedQty().compareTo(new BigDecimal("30")));
assertTrue(updated.getFullRework());
```

- [ ] **Step 2: Run the focused test and verify RED**

Run:

```powershell
mvn -pl yudao-module-project/yudao-module-project-biz -Dtest=ProjectAcceptanceApplicationServiceImplTest test
```

Expected: captured quantities remain `12/18`.

- [ ] **Step 3: Normalize before quantity validation and record creation**

After locking the application and confirming its batch quantity, canonicalize the command:

```java
private void normalizeWholeOrderRework(ProjectAcceptanceApplicationProcessReqVO reqVO) {
    if (!Boolean.TRUE.equals(reqVO.getFullRework())) return;
    reqVO.setQualifiedQty(BigDecimal.ZERO);
    reqVO.setUnqualifiedQty(reqVO.getBatchQty());
}
```

Then run the existing sum/scale/text checks and use only the normalized values for the acceptance record, application result/status, snapshots, and rework creation. Exactly one rework record continues to be generated by the existing acceptance service.

- [ ] **Step 4: Run the focused test and verify GREEN**

Run the command from Step 2. Expected: the whole-order regression passes and ordinary partial rework tests retain their original quantities.

### Task 4: Replace raw reinspection IDs and lock whole-order quantities on PC

**Files:**
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/api/project/quality/acceptanceApplication/index.ts`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/api/project/quality/reworkRecord.ts`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/reworkRecord/index.vue`
- Test: `yudao-ui/yudao-ui-admin-vue3/tests/project/o7-pc-acceptance-application.test.mjs`
- Test: `yudao-ui/yudao-ui-admin-vue3/tests/project/mat017c-quality-acceptance-pages.test.mjs`

- [ ] **Step 1: Write failing interaction tests**

Cover these observable behaviors:

```js
assert.equal(sourceSelect.attributes('data-field'), 'form-sourceAcceptanceId')
assert.equal(reworkSelect.attributes('data-field'), 'form-reworkId')
assert.match(reworkSelect.text(), /测试项目1 · 初验返工 · RW-123-1/)

await fullReworkSwitch.setValue(true)
assert.equal(qualifiedInput.attributes('disabled'), '')
assert.equal(unqualifiedInput.attributes('disabled'), '')
assert.equal(state.formData.qualifiedQty, '0')
assert.equal(state.formData.unqualifiedQty, '30')
```

Also assert project changes clear stale source/rework IDs and load the new project's options.

- [ ] **Step 2: Run PC tests and verify RED**

Run:

```powershell
node --test yudao-ui/yudao-ui-admin-vue3/tests/project/o7-pc-acceptance-application.test.mjs yudao-ui/yudao-ui-admin-vue3/tests/project/mat017c-quality-acceptance-pages.test.mjs
```

Expected: raw inputs remain, display names are absent, and whole-order inputs remain editable.

- [ ] **Step 3: Implement linked dropdown state**

Add the exact option type and API:

```ts
export interface ProjectAcceptanceReinspectionOptionVO {
  reworkId: string
  reworkNo: string
  sourceAcceptanceId: string
  sourceAcceptanceNo: string
  sourceAcceptanceType: 'initial' | 'reinspection'
  projectId: string
  projectName: string
  displayName: string
}
```

Replace both raw inputs with `el-select`. Load options when a reinspection project is selected; selecting a rework automatically sets its source acceptance ID, selecting a source filters the rework list, and changing project clears both values. The visible source label is `项目名 · 初验/复验 · 验收单号`; the visible rework label is the backend `displayName`.

- [ ] **Step 4: Implement whole-order UI locking**

Use a single deterministic helper from the switch watcher and process-form initialization:

```ts
const applyWholeOrderQuantities = () => {
  if (formMode.value !== 'process' || !formData.fullRework) return
  formData.qualifiedQty = '0'
  formData.unqualifiedQty = formData.batchQty
}
```

Set `:disabled="formData.fullRework"` on both inputs. Validation must keep requiring problem description and rework requirement because the canonical unqualified quantity is positive.

- [ ] **Step 5: Display the derived rework name**

Add `displayName` and `sourceAcceptanceType` to `ProjectReworkRecordVO`. Use `displayName || reworkNo` in the list primary column, finish confirmation, finish dialog, and detail heading while retaining the raw rework number in the detail fields.

- [ ] **Step 6: Run PC tests and verify GREEN**

Run the command from Step 2. Expected: both files pass and the Vite modules for the acceptance and rework pages return HTTP 200 from `127.0.0.1:5173`.

### Task 5: Keep project main status aligned with active rework

**Files:**
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/dal/mysql/quality/ProjectReworkRecordMapper.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/material/ProjectFulfillmentProgressService.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/material/ProjectFulfillmentProgressServiceImpl.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/quality/ProjectReworkServiceImpl.java`
- Test: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/material/ProjectFulfillmentProgressServiceImplTest.java`
- Test: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/quality/ProjectReworkServiceImplTest.java`

- [ ] **Step 1: Add failing state-machine regressions**

Cover both directions: an active `pending_rectification` or `rectifying` record takes precedence over pending acceptance and targets project status `reworking`; finishing the last active rectification recalculates the project back to `pending_acceptance`.

- [ ] **Step 2: Implement the deterministic state priority**

Add a tenant-scoped mapper existence query for active rectification states. Check it before acceptance progress in the fulfillment resolver. Add `reconcileAfterRework` so rework completion uses the same lifecycle policy and audit path as other fulfillment transitions.

- [ ] **Step 3: Run focused tests and verify GREEN**

Verify that pending reinspection alone does not count as active rectification, and that unrelated inbound/outbound state calculations remain unchanged.

### Task 6: Verify cross-layer invariants and update the running backend

**Files:**
- Modify: `docs/MANUAL_ACCEPTANCE_TASKS.md`

- [ ] **Step 1: Run static and focused regression checks**

Run:

```powershell
git diff --check
node --test yudao-ui/yudao-ui-admin-vue3/tests/project/o7-pc-acceptance-application.test.mjs yudao-ui/yudao-ui-admin-vue3/tests/project/mat017c-quality-acceptance-pages.test.mjs
```

Expected: no whitespace errors and all selected PC tests pass.

- [ ] **Step 2: Run backend tests or record the exact repository blocker**

Run the three focused Java test classes from Tasks 1–3. If unrelated stale test sources prevent execution, run the established host-local skip-test package command only after compiling the changed main sources, and report that Java tests did not execute.

- [ ] **Step 3: Update only the backend service**

Build the existing server image and replace only `yudao-server` through the repository Docker Compose workflow. Do not rebuild PC/H5, nginx, MySQL, Redis, or pgvector. Wait for `http://127.0.0.1:48080/actuator/health` to return HTTP 200 with `{"status":"UP"}`.

- [ ] **Step 4: Perform non-destructive runtime checks**

Verify the OpenAPI paths for project options and reinspection options, and fetch the PC Vite modules from `127.0.0.1:5173`. Do not create, process, finish, rework, or alter real business records on the user's behalf.

- [ ] **Step 5: Record exact evidence**

Update MAT-062 with test counts, build/runtime evidence, remaining manual checks, and any unrelated blocker. Keep status `待手验` until the original accounts verify tenant-wide project choice, linked reinspection, ordinary rework, and whole-order rework.
