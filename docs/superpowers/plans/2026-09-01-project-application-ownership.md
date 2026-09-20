# Project Application Ownership Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Make cost, material-requisition, and plan applications self-owned, self-applied, draft-delete-only, withdrawable only before any approval task completes, and read-only to every other visible user.

**Architecture:** Add a small deterministic project-domain action policy and a read-only Flowable-history adapter inside `yudao-module-project`; controllers always pass the authenticated user/dept and services enforce ownership before writes. Responses carry server-computed `availableActions`, while PC/H5 only render actions included by the backend and retain existing menu permissions. Project business approval entry points remain limited to approve/reject without modifying Yudao BPM source.

**Tech Stack:** Java 8, Spring Boot, MyBatis-Plus, Flowable `HistoryService`, JUnit 5/Mockito, Vue 3, TypeScript, Element Plus, Vant, Vite.

---

### Task 1: Add the shared ownership and approval-progress policy

**Files:**
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/enums/ProjectApplicationActionEnum.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/approval/ProjectApplicationActionPolicy.java`
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/approval/ProjectApplicationApprovalProgressService.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/enums/ErrorCodeConstants.java`
- Test: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/approval/ProjectApplicationActionPolicyTest.java`
- Test: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/approval/ProjectApplicationApprovalProgressServiceTest.java`

- [ ] **Step 1: Add regression tests for the complete action matrix**

```java
assertEquals(setOf(EDIT, SUBMIT, DELETE), policy.availableActions(244L, "244", "draft", true, false, false));
assertEquals(setOf(WITHDRAW), policy.availableActions(244L, "244", "processing", true, false, false));
assertTrue(policy.availableActions(244L, "244", "processing", true, true, false).isEmpty());
assertTrue(policy.availableActions(1L, "244", "draft", true, false, false).isEmpty());
assertTrue(policy.availableActions(244L, null, "draft", true, false, false).isEmpty());
assertEquals(setOf(CHANGE), policy.availableActions(244L, "244", "confirmed", true, true, true));
```

- [ ] **Step 2: Add explicit shared errors**

```java
ErrorCode APPLICATION_OWNER_ONLY = new ErrorCode(1_050_200_005, "只能操作本人创建的申请");
ErrorCode APPLICATION_DRAFT_DELETE_ONLY = new ErrorCode(1_050_200_006, "只有最新草稿可以删除");
ErrorCode APPLICATION_WITHDRAW_NODE_PROCESSED = new ErrorCode(1_050_200_007, "已有审批节点处理，不能撤回");
ErrorCode APPLICATION_APPROVAL_PROGRESS_QUERY_FAILED = new ErrorCode(1_050_200_008, "审批进度查询失败，暂不能撤回");
```

- [ ] **Step 3: Implement the pure action policy**

```java
public Set<ProjectApplicationActionEnum> availableActions(Long loginUserId, String creator, String status,
        Boolean latestFlag, boolean approvalNodeCompleted, boolean supportsChange) {
    if (!isOwner(loginUserId, creator) || Boolean.FALSE.equals(latestFlag)) return Collections.emptySet();
    if (ProjectApprovalStatusEnum.DRAFT.getStatus().equals(status)) return EnumSet.of(EDIT, SUBMIT, DELETE);
    if (isProcessing(status) && !approvalNodeCompleted) return EnumSet.of(WITHDRAW);
    if (supportsChange && isApproved(status)) return EnumSet.of(CHANGE);
    return Collections.emptySet();
}

public void assertOwner(Long loginUserId, String creator) {
    if (!isOwner(loginUserId, creator)) throw exception(APPLICATION_OWNER_ONLY);
}
```

- [ ] **Step 4: Implement the bulk and single-instance approval-progress reader**

```java
public Set<String> getProcessInstancesWithCompletedApprovalTask(Collection<String> processInstanceIds) {
    if (CollUtil.isEmpty(processInstanceIds)) return Collections.emptySet();
    try {
        return historyService.createHistoricTaskInstanceQuery()
                .processInstanceIdIn(processInstanceIds.toArray(new String[0])).finished().list().stream()
                .filter(task -> !START_USER_NODE_ID.equals(task.getTaskDefinitionKey()))
                .map(HistoricTaskInstance::getProcessInstanceId).collect(Collectors.toSet());
    } catch (RuntimeException ex) {
        throw exception(APPLICATION_APPROVAL_PROGRESS_QUERY_FAILED);
    }
}
```

- [ ] **Step 5: Add focused tests but do not execute them under the user's manual-test instruction**

Expected review evidence: tests compile with production sources; the mocked history query proves start-user tasks are excluded and query failures fail closed.

- [ ] **Step 6: Commit only Task 1 files**

```powershell
git add -- yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/enums/ProjectApplicationActionEnum.java yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/approval/ProjectApplicationActionPolicy.java yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/approval/ProjectApplicationApprovalProgressService.java yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/enums/ErrorCodeConstants.java yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/approval/ProjectApplicationActionPolicyTest.java yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/approval/ProjectApplicationApprovalProgressServiceTest.java
git commit -m "feat: add project application ownership policy"
```

### Task 2: Enforce authenticated applicant and owner-only writes for cost applications

**Files:**
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/cost/ProjectCostApplyController.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/mobile/ProjectMobileApplyController.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/cost/ProjectCostApplyService.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/cost/ProjectCostApplyServiceImpl.java`
- Test: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/cost/ProjectCostApplyServiceImplTest.java`
- Test: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/controller/admin/cost/ProjectCostApplyControllerTest.java`

- [ ] **Step 1: Change service signatures so every PC write receives authenticated identity**

```java
Long createCostApply(Long loginUserId, Long loginDeptId, ProjectCostApplySaveReqVO reqVO);
void updateCostApply(Long loginUserId, ProjectCostApplySaveReqVO reqVO);
void withdrawCostApply(Long loginUserId, Long id, String reason);
```

- [ ] **Step 2: Make creation ignore client applicant fields**

```java
createReqVO.setApplicantUserId(loginUserId);
createReqVO.setApplicantDeptId(requireLoginDeptId(loginDeptId));
ProjectCostApplyDO costApply = BeanUtils.toBean(createReqVO, ProjectCostApplyDO.class);
```

- [ ] **Step 3: Enforce `creator` ownership before update, delete, submit, withdraw, and change**

```java
ProjectCostApplyDO apply = validateCostApplyExistsForUpdate(id);
applicationActionPolicy.assertOwner(loginUserId, apply.getCreator());
```

Delete additionally requires `draft` and `latestFlag=true`; change requires an approved/confirmed latest source. Never fall back to `applicantUserId` when `creator` is missing.

- [ ] **Step 4: Add transactional withdraw-to-terminal behavior**

```java
applicationApprovalProgressService.assertNoCompletedApprovalTask(apply.getProcessInstanceId());
processInstanceApi.cancelProcessInstanceByAdmin(loginUserId, apply.getProcessInstanceId(), normalizedReason);
projectCostApplyMapper.updateById(ProjectCostApplyDO.builder().id(id)
        .approvalStatus(ProjectApprovalStatusEnum.WITHDRAWN.getStatus())
        .processInstanceId(apply.getProcessInstanceId()).build());
```

Record `cost_apply_withdraw`, preserve the process instance link and attachments/custom data, and do not create a draft or version.

- [ ] **Step 5: Add PC and H5 withdraw/delete endpoints**

```java
@PostMapping("/withdraw")
public CommonResult<Boolean> withdrawCostApply(@RequestParam Long id, @RequestParam @NotBlank String reason) {
    projectCostApplyService.withdrawCostApply(getLoginUserId(), id, reason);
    return success(true);
}
```

The mobile controller delegates to the same service and authenticated user; no mobile-only authorization rule is allowed.

- [ ] **Step 6: Update existing tests for owner/non-owner, forged applicant, delete state, and withdraw progress**

Expected assertions: non-owner calls perform no mapper write and no BPM call; forged applicant/dept are overwritten; a completed approval task blocks cancellation; successful withdrawal writes `withdrawn` exactly once.

### Task 3: Apply the same rules to material requisitions

**Files:**
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/material/ProjectMaterialRequisitionController.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/mobile/ProjectMobileApplyController.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/material/ProjectMaterialRequisitionService.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/material/ProjectMaterialRequisitionServiceImpl.java`
- Test: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/material/ProjectMaterialRequisitionServiceImplTest.java`
- Test: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/controller/admin/material/ProjectMaterialRequisitionControllerTest.java`

- [ ] **Step 1: Pass login user/dept to PC create and login user to update**

```java
Long createMaterialRequisition(Long loginUserId, Long loginDeptId, ProjectMaterialRequisitionSaveReqVO reqVO);
void updateMaterialRequisition(Long loginUserId, ProjectMaterialRequisitionSaveReqVO reqVO);
```

- [ ] **Step 2: Overwrite applicant identity and assert owner at every write entry**

Use the same `ProjectApplicationActionPolicy.assertOwner` call before item updates, delete, submit, withdraw, and change. Validate before deleting old item rows so rejected requests have no side effects.

- [ ] **Step 3: Replace mobile “取消草稿” with owner-only logical delete**

```java
@DeleteMapping("/material-requisition/delete")
public CommonResult<Boolean> deleteMyMaterialRequisition(@RequestParam Long id) {
    projectMaterialRequisitionService.deleteMaterialRequisition(getLoginUserId(), id);
    return success(true);
}
```

Remove the mobile cancellation path from the active API/UI; do not produce a new `canceled` record.

- [ ] **Step 4: Tighten the existing withdrawal**

Before `cancelProcessInstanceByAdmin`, call `assertNoCompletedApprovalTask`. Preserve the original record as `withdrawn`, retain `processInstanceId`, and create no successor.

- [ ] **Step 5: Update service/controller tests**

Cover forged applicant, non-owner update/delete/submit/change/withdraw, draft-only delete, completed-node withdrawal rejection, and zero writes before validation.

### Task 4: Apply draft delete and ownership rules to plan approvals

**Files:**
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/plan/ProjectPlanApprovalController.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/plan/ProjectPlanApprovalService.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/plan/ProjectPlanApprovalServiceImpl.java`
- Test: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/plan/ProjectPlanApprovalServiceImplTest.java`
- Test: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/controller/admin/plan/ProjectPlanApprovalControllerTest.java`

- [ ] **Step 1: Keep server-overwritten applicant/dept and add owner checks**

```java
ProjectPlanApprovalDO plan = validatePlanApprovalForUpdate(id);
applicationActionPolicy.assertOwner(loginUserId, plan.getCreator());
```

Apply before update, submit, delete, and withdraw.

- [ ] **Step 2: Replace draft cancellation with logical deletion**

```java
void deletePlanApproval(Long loginUserId, Long id);

@DeleteMapping("/delete")
public CommonResult<Boolean> deletePlanApproval(@RequestParam Long id) {
    projectPlanApprovalService.deletePlanApproval(getLoginUserId(), id);
    return success(true);
}
```

Remove the active `/cancel` endpoint and its canceled-status write. Only a creator-owned draft without a process instance may be deleted.

- [ ] **Step 3: Reuse both persisted marker and shared history check for withdrawal**

Fail immediately when the plan first-node marker exists; otherwise query Flowable history and fail closed. Successful withdrawal remains `withdrawn` and preserves the process-instance link.

- [ ] **Step 4: Update tests for owner-only plan writes and deletion**

Assert admin/non-owner rejection, invalid creator fail-closed, first-node marker rejection, Flowable history rejection, and successful terminal withdrawal.

### Task 5: Return server-computed `availableActions` on PC and H5 reads

**Files:**
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/approval/ProjectApplicationActionAssembler.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/cost/vo/ProjectCostApplyRespVO.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/material/vo/ProjectMaterialRequisitionRespVO.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/plan/vo/ProjectPlanApprovalRespVO.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/cost/ProjectCostApplyController.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/material/ProjectMaterialRequisitionController.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/plan/ProjectPlanApprovalController.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/mobile/ProjectMobileApplyController.java`
- Test: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/approval/ProjectApplicationActionAssemblerTest.java`

- [ ] **Step 1: Add non-persisted response fields**

```java
@JsonIgnore
private String creator;

@Schema(description = "当前登录用户可执行的申请动作")
private Set<ProjectApplicationActionEnum> availableActions;
```

- [ ] **Step 2: Batch-compute approval progress and action sets**

```java
Set<String> completed = progressService.getProcessInstancesWithCompletedApprovalTask(processIds);
response.setAvailableActions(policy.availableActions(loginUserId, response.getCreator(), status,
        latestFlag, completed.contains(response.getProcessInstanceId()), supportsChange));
```

Do one history query per page/list, not one per row. A history-query failure must fail the response rather than grant withdrawal.

- [ ] **Step 3: Pass `getLoginUserId()` through page, detail, version-chain, and mobile “my application” assembly**

Name assembly remains unchanged; action assembly runs after Bean conversion and before returning the response.

- [ ] **Step 4: Test action differences for owner, admin/non-owner, completed task, non-latest version, and missing creator**

### Task 6: Make PC pages render only backend-authorized actions and self applicant fields

**Files:**
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/api/project/costApply/index.ts`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/api/project/materialRequisition/index.ts`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/api/project/planApproval/index.ts`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/CostApplyForm.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/MaterialRequisitionForm.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/planApprovalActions.mjs`
- Test: `yudao-ui/yudao-ui-admin-vue3/tests/project/o7-pc-cost-apply.test.mjs`
- Test: `yudao-ui/yudao-ui-admin-vue3/tests/project/o7-pc-plan-approval.test.mjs`

- [ ] **Step 1: Add the shared TypeScript action union**

```ts
export type ProjectApplicationAction = 'EDIT' | 'SUBMIT' | 'DELETE' | 'WITHDRAW' | 'CHANGE'
availableActions?: ProjectApplicationAction[]
```

- [ ] **Step 2: Initialize applicant fields from the current user and keep the selector disabled**

```ts
const userStore = useUserStore()
formData.value.applicantUserId = String(userStore.getUser.id)
formData.value.applicantDeptId = String(userStore.getUser.deptId)
```

`ApplicantDeptFields` remains a name resolver but is always disabled in create/update/change. Backend remains authoritative.

- [ ] **Step 3: Replace local state-only button predicates**

```ts
const canAction = (row: ApplicationVO, action: ProjectApplicationAction) =>
  row.availableActions?.includes(action) === true
```

Keep existing `v-hasPermi` checks in addition to `canAction`; no action row is shown when the array is empty.

- [ ] **Step 4: Add cost/material withdraw dialogs and replace plan cancel with delete**

Withdrawal requires a nonblank reason and calls the new endpoint. Draft deletion uses the existing confirmation wording and delete permission. Plan no longer displays “取消”.

- [ ] **Step 5: Update source-based regression tests without running them**

Tests assert that `availableActions` is mandatory for write buttons and that no applicant selector is interactive.

### Task 7: Align H5 cost/material application actions

**Files:**
- Modify: `mobile-h5/src/api/mobileApply.ts`
- Modify: `mobile-h5/src/views/ApplyListPage.vue`
- Modify: `mobile-h5/src/views/CostApplyFormPage.vue`
- Modify: `mobile-h5/src/views/MaterialApplyFormPage.vue`
- Test: `mobile-h5/tests/applyListPage.test.ts`
- Test: `mobile-h5/tests/costApplyFormInteractions.test.ts`

- [ ] **Step 1: Add `availableActions`, cost withdraw/delete, and material delete APIs**

```ts
export type ProjectApplicationAction = 'EDIT' | 'SUBMIT' | 'DELETE' | 'WITHDRAW' | 'CHANGE'
export const withdrawCostApply = (id: string, reason: string) => request.post({
  url: '/project/mobile/cost-apply/withdraw', params: { id, reason }
})
export const deleteCostApply = (id: string) => request.delete({
  url: '/project/mobile/cost-apply/delete', params: { id }
})
```

- [ ] **Step 2: Render edit/submit/delete/withdraw solely from backend actions**

Remove the active `cancelMaterialRequisition` path and “取消领料草稿” copy. Both types use “删除草稿” and a delete confirmation; both use the same withdrawal-reason sheet.

- [ ] **Step 3: Keep create forms self-only**

H5 request payloads continue omitting applicant identity; server overwrites it. Edit routes are entered only when `EDIT` is present.

- [ ] **Step 4: Update H5 regression fixtures**

Fixtures explicitly include action arrays; test owner and read-only cards, cost and material withdraw, draft deletion, retry, and absence of buttons for admin/non-owner fixtures.

### Task 8: Lock business approval task operations to approve/reject

**Files:**
- Runtime configuration: current tenant's selected cost, material-requisition, and plan-approval process models through existing BPM model APIs/UI
- Verify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/approval/ProjectApprovalCenterController.java`
- Verify: `mobile-h5/src/views/ApprovalDetailPage.vue`

- [ ] **Step 1: Verify project business entry points expose only approve/reject**

Expected code surface:

```text
PUT /project/approval-center/approve
PUT /project/approval-center/reject
```

No project-business controller endpoint may expose transfer, delegate, add-sign, return, or copy.

- [ ] **Step 2: Inspect the selected cost/material/plan process models**

For every approval user task, set `buttonsSetting` to enable only `APPROVE` and `REJECT`, then publish a new definition version using the existing model workflow. Do not edit Yudao BPM source or Flowable runtime tables.

- [ ] **Step 3: Record the in-flight-instance limitation**

Existing instances remain bound to their deployed definitions. Do not rewrite runtime tables; verify new submissions against the newly published definitions and report any old in-flight instance separately.

### Task 9: Static verification and hot deployment

**Files:**
- Modify: `docs/MANUAL_ACCEPTANCE_TASKS.md`

- [ ] **Step 1: Run diff and source-contract checks on the host**

```powershell
git diff --check
rg -n "cancelMyMaterialRequisition|cancelPlanApproval|取消领料草稿|取消计划" yudao-module-project/yudao-module-project-biz/src/main mobile-h5/src yudao-ui/yudao-ui-admin-vue3/src/views/project
```

Expected: no whitespace errors; no active cancellation UI/service path for the three applications.

- [ ] **Step 2: Check Vite hot-update modules**

```powershell
curl.exe -f http://127.0.0.1:5173/src/views/project/costApply/index.vue
curl.exe -f http://127.0.0.1:5173/src/views/project/materialRequisition/index.vue
curl.exe -f http://127.0.0.1:5173/src/views/project/planApproval/index.vue
curl.exe -f http://127.0.0.1:5175/src/views/ApplyListPage.vue
```

Expected: HTTP 200 for all four modules. Do not build or replace nginx/frontend images.

- [ ] **Step 3: Compile/package without running tests, per user instruction**

```powershell
mvn -o -pl :yudao-server -am -Dmaven.test.skip=true package
```

Expected: `BUILD SUCCESS` and exit code 0. Automated business tests remain unexecuted and must not be reported as passing.

- [ ] **Step 4: Hot-update only the backend server container**

Use `script/docker/docker-compose.dev.yml`, create a rollback image tag, rebuild/replace only `yudao-server`, and verify:

```powershell
curl.exe -f http://127.0.0.1:48080/actuator/health
```

Expected JSON contains `"status":"UP"`; MySQL, Redis, pgvector, nginx, PC Vite, and H5 Vite container identities/start times remain unchanged.

- [ ] **Step 5: Update MAT-051 evidence**

Record exact modified files, compilation output, server image/rollback tag, health response, process-model publication result, skipped tests, and the user's manual matrix: owner draft actions, non-owner/admin read-only, pre-node withdrawal, post-node withdrawal rejection, and approve/reject-only tasks.
