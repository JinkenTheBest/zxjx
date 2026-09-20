# PC Cost Ledger Date Filter Binding Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Make the PC cost-ledger `occurDate[0]` and `occurDate[1]` query parameters bind to `LocalDate[]` without changing the frontend or global Axios serialization.

**Architecture:** Keep the existing request contract and mapper query unchanged. Add the repository-standard Spring date-format annotation at the request VO boundary so MVC performs deterministic `yyyy-MM-dd` conversion before the controller and service are invoked.

**Tech Stack:** Java 8 time API, Spring MVC `@DateTimeFormat`, Maven, Vue 3/Vite manual acceptance page

---

## Rule exception

`docs/MANUAL_ACCEPTANCE_TASKS.md` explicitly prohibits adding or running automated tests for manual-acceptance tasks. Therefore this plan does not add a MockMvc test even though such a test would normally be the preferred TDD regression. The existing screenshot and backend conversion exception provide the failing case; verification uses compilation plus the same real HTTP/UI request after the backend is updated.

### Task 1: Bind the date range at the HTTP request boundary

**Files:**
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/ledger/vo/ProjectCostLedgerPageReqVO.java`
- Modify after verification: `docs/MANUAL_ACCEPTANCE_TASKS.md`

- [x] **Step 1: Confirm the failing request and the clean target file**

Inspect the current target diff and preserve any unrelated user changes:

```powershell
git diff -- yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/ledger/vo/ProjectCostLedgerPageReqVO.java
```

Expected: no existing diff in the target VO. The captured failure is `Failed to convert ... occurDate[0] ... value [2026-08-31]`.

- [x] **Step 2: Add the minimal binding annotation**

Add the Spring annotation import and the existing date-format constant import, then annotate only `occurDate`:

```java
import org.springframework.format.annotation.DateTimeFormat;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY;

@Schema(description = "Occurrence date range")
@DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY)
private LocalDate[] occurDate;
```

Do not modify `ProjectReceiptRecordPageReqVO`, `ProjectStockLedgerPageReqVO`, Axios configuration, mapper filtering, or database code.

- [x] **Step 3: Compile the affected backend module**

Run from the repository root on the host:

```powershell
mvn -pl yudao-module-project/yudao-module-project-biz -am -DskipTests compile
```

Expected: Maven exits `0` with `BUILD SUCCESS`. If unrelated modules fail or the command exceeds the task budget, report the exact output instead of claiming success.

Execution note: the first default incremental run was stopped after Maven chose to recompile all 737 project sources. The second run used the compiler plugin's official `-Dmaven.compiler.useIncrementalCompilation=false` option; because the shared working tree still had 648 newer sources, the target module took 10:17 and the full 22-module reactor took 11:53, but every module finished `SUCCESS`. A separate direct compilation of the modified VO also exited `0`.

- [ ] **Step 4: Re-run the real filter request**

With the backend serving the updated classes, open the PC cost ledger and select `2026-08-31` to `2026-08-31`.

Deployment note: a clean export of commit `9c45726b` was packaged with Maven across all 24 required modules (`BUILD SUCCESS`, 21:55 total), built as image `yudao-server:mat-067`, and deployed to the local `yudao-server` container. The running image matches the new artifact and `http://127.0.0.1:48080/actuator/health` returns `UP` with HTTP 200. The browser has no authenticated session or supplied password, so the real filtered request remains a user hand-verification step.

Expected:

- the request contains `occurDate[0]=2026-08-31` and `occurDate[1]=2026-08-31`;
- no `LocalDate` conversion toast appears;
- the table returns only authorized rows whose occurrence date is within the closed interval;
- clearing the date range still loads the authorized unfiltered list.

- [x] **Step 5: Record the manual-acceptance state**

Update only the `MAT-067` row to `已修复，待手验` and record the exact compile/runtime evidence. Do not alter the state of `MAT-068`.

- [x] **Step 6: Commit only the task files**

```powershell
git add docs/superpowers/plans/2026-09-07-cost-ledger-date-filter-binding.md `
  yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/ledger/vo/ProjectCostLedgerPageReqVO.java
git commit -m "fix: bind cost ledger date range"
```

Because `docs/MANUAL_ACCEPTANCE_TASKS.md` already contains unrelated working-tree changes, leave it unstaged unless its exact existing ownership is resolved.
