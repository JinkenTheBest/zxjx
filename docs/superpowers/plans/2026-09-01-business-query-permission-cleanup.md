# Business Query Permission Cleanup Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Remove project-business query operation authorization while preserving menu visibility, authentication, tenancy, data scope, and every non-query permission.

**Architecture:** Treat `*:query` as a page-menu signal in PC/H5, but no longer as a backend method-authorization gate. Remove only project-module `@PreAuthorize` expressions ending in `:query`; retain service/mapper access rules and all create/update/delete/submit/approve/upload permissions. Embedded read-only panels such as attachments and operation logs must no longer hide behind their own query permission.

**Tech Stack:** Spring Boot, Spring Security method annotations, Java/JUnit 5, Vue 3, Element Plus, TypeScript.

---

### Task 1: Add the query-permission contract

**Files:**
- Create: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/permission/ProjectControllerQueryPermissionContractTest.java`
- Modify: eight existing controller tests that explicitly require query annotations under `controller/admin/{ai,attachment,material,operationlog,outsourcing,trace}`

- [ ] **Step 1: Write the contract test**

Walk `src/main/java/.../controller` and fail when a line matches the exact project query guard:

```java
private static final Pattern QUERY_GUARD = Pattern.compile(
        "@PreAuthorize\\(\"@ss\\.hasPermission\\('[^']+:query'\\)\"\\)");

@Test
void projectControllersShouldNotRequireQueryOperationPermission() throws IOException {
    try (Stream<Path> files = Files.walk(CONTROLLER_ROOT)) {
        List<String> violations = files.filter(path -> path.toString().endsWith(".java"))
                .flatMap(ProjectControllerQueryPermissionContractTest::queryGuardLines)
                .toList();
        assertTrue(violations.isEmpty(), () -> "Query guards remain: " + violations);
    }
}
```

- [ ] **Step 2: Replace stale assertions**

For query methods, assert `getAnnotation(PreAuthorize.class)` is null. Keep every assertion for create/update/delete/analyze/export and other non-query actions unchanged. Do not modify seed permission tests because menu permission values remain valid.

- [ ] **Step 3: Record test command without executing it**

Command reserved for later authorization:

```powershell
mvn -pl :yudao-module-project-biz -Dtest=ProjectControllerQueryPermissionContractTest test
```

Expected: PASS with zero query guards. Current user instruction is manual acceptance, so do not execute automated tests in this task.

### Task 2: Remove query guards batch A (files 01-10)

**Files:** controllers `ai/*`, `approval/*`, `attachment/ProjectAttachmentRecordController.java`, `config/ProjectConfigController.java`, `config/ProjectFieldDefController.java`, and `config/ProjectFieldPermissionController.java`.

- [ ] **Step 1:** Delete only lines shaped like:

```java
@PreAuthorize("@ss.hasPermission('project:anything:query')")
```

- [ ] **Step 2:** Confirm query guards are absent in these ten files and non-query guards are unchanged.
- [ ] **Step 3:** Save a checkpoint in `docs/MANUAL_ACCEPTANCE_TASKS.md` and planning progress.

### Task 3: Remove query guards batch B (files 11-20)

**Files:** remaining `config/*`, `contract/ProjectContractController.java`, `cost/ProjectCostApplyController.java`, `dashboard/ProjectDashboardController.java`, and `delivery/ProjectDeliverySignoffController.java`.

- [ ] **Step 1:** Remove only `:query` PreAuthorize lines.
- [ ] **Step 2:** Re-scan the batch and verify write guards remain.
- [ ] **Step 3:** Save the batch checkpoint.

### Task 4: Remove query guards batch C (files 21-30)

**Files:** `dispatch`, `ledger`, `material`, `mobile/ProjectMobileAcceptanceController.java`, `mobile/ProjectMobileContractController.java`, and `operationlog` controllers.

- [ ] **Step 1:** Remove only `:query` PreAuthorize lines.
- [ ] **Step 2:** Re-scan the batch and verify write guards remain.
- [ ] **Step 3:** Save the batch checkpoint.

### Task 5: Remove query guards batch D (files 31-40)

**Files:** all five outsourcing controllers, plan approval, print template, process handover/task/template controllers.

- [ ] **Step 1:** Remove only `:query` PreAuthorize lines.
- [ ] **Step 2:** Re-scan the batch and verify confirm/reverse/release/update/delete guards remain.
- [ ] **Step 3:** Save the batch checkpoint.

### Task 6: Remove query guards batch E (files 41-50)

**Files:** progress, quality, receipt, report, technical, trace, and warranty controllers.

- [ ] **Step 1:** Remove only `:query` PreAuthorize lines, including the three read-only POST endpoints.
- [ ] **Step 2:** Re-scan the entire project controller tree; expected query guard count is zero.
- [ ] **Step 3:** Compare the set/count of all non-query PreAuthorize lines before and after; expected difference is zero.

### Task 7: Remove embedded read-panel query gates

**Files:**
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/shared/ProjectOperationLogPanel.vue`
- Modify: project pages that conditionally hide operation logs, attachments, or print preview with `project:operation-log:query`, `project:attachment:query`, or `project:print-template:query`
- Modify: affected project source-contract tests

- [ ] **Step 1:** Remove `checkPermi` branches that block read-only embedded panels.
- [ ] **Step 2:** Keep create/delete/upload buttons guarded by their existing non-query permissions.
- [ ] **Step 3:** Keep PC/H5 page route and navigation checks for page-menu permissions such as `project:cost-apply:query`.
- [ ] **Step 4:** Run static source scans; expected embedded query-gate count is zero while menu-route query references remain.

### Task 8: Verify and deploy the backend

- [ ] **Step 1:** Run `git diff --check`; expected exit code 0.
- [ ] **Step 2:** Run Java source syntax/package compilation with tests skipped, because the user requested manual acceptance.
- [ ] **Step 3:** Build a versioned `yudao-server` image and replace only the server container; do not restart MySQL, Redis, pgvector, nginx, PC Vite, or H5 Vite.
- [ ] **Step 4:** Verify `http://127.0.0.1:48080/actuator/health` returns HTTP 200 and `UP`.
- [ ] **Step 5:** Leave business requests to the user; do not impersonate users or submit applications.

## Self-review

- Coverage: all 50 files and 125 query guards are partitioned into five batches; embedded frontend read gates and stale tests are included.
- Placeholder scan: no TBD/TODO steps.
- Type consistency: permission suffix is always `:query`; all non-query guards remain outside the removal pattern.

