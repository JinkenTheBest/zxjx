# Project Report Center Redesign Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the ambiguous 15-entry generic report table with 13 understandable domain reports whose query and export operations use the same filters, grouping, sorting, cutoff date, row structure, and order.

**Architecture:** Keep the existing dashboard aggregations and legacy report codes as the compatibility source, but add a report presentation registry that turns source rows into named summary cards and dimension-specific sections. Query remains the single execution path; export converts its request into the same query criteria and writes the resulting sections, so there is no second filter/sort/group implementation. The PC page becomes a small orchestration container with dedicated catalog, criteria, and result components.

**Tech Stack:** Java 8, Spring Boot 2.7, MyBatis-Plus, FastExcel, Vue 3, TypeScript, Element Plus, Vite.

**Manual-acceptance constraint:** `docs/MANUAL_ACCEPTANCE_TASKS.md` forbids adding or running automated tests for `MAT-068`. Verification therefore uses source/diff checks, Maven compilation without test compilation, Vite module loading, authenticated API comparison when credentials are available, and user hand verification. Existing tests are read as compatibility evidence but are not edited or executed in this task.

---

## Checkpoint 1: One criteria object for query and export

### Task 1: Extend the request contract without breaking legacy codes

**Files:**
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/report/vo/ProjectReportQueryReqVO.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/report/vo/ProjectReportExportReqVO.java`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/api/project/report/index.ts`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/report/reportRequest.mjs`

- [x] **Step 1: Add the cutoff date to query criteria**

Add `LocalDate asOfDate` to `ProjectReportQueryReqVO` with `@DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY)`. This lets monthly snapshot query and export share the same cutoff value.

- [x] **Step 2: Make export carry the complete criteria**

Keep `ProjectReportExportReqVO` as a dedicated controller VO, but add validated `filters`, `groupBy`, and `sorts` using the nested query request types. Add a deterministic converter:

```java
public ProjectReportQueryReqVO toQueryRequest() {
    return new ProjectReportQueryReqVO()
            .setReportCode(reportCode)
            .setFilters(filters)
            .setGroupBy(groupBy)
            .setSorts(sorts)
            .setAsOfDate(asOfDate);
}
```

- [x] **Step 3: Use one frontend request builder**

Extend `buildReportQueryRequest` to accept `asOfDate`; omit it when blank. Define `ProjectReportExportReqVO` in TypeScript as the same criteria shape rather than `{ reportCode }` only.

- [x] **Step 4: Verify contract text statically**

Run:

```powershell
rg -n "filters|groupBy|sorts|asOfDate|toQueryRequest" `
  yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/report/vo `
  yudao-ui/yudao-ui-admin-vue3/src/api/project/report/index.ts `
  yudao-ui/yudao-ui-admin-vue3/src/views/project/report/reportRequest.mjs
```

Expected: query and export contracts expose the same four criteria fields and only query keeps `aiAnalyze` compatibility.

### Task 2: Route export through the query execution result

**Files:**
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/report/ProjectReportExcelWriter.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/report/ProjectReportController.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/report/ProjectReportQueryServiceImpl.java`

- [x] **Step 1: Pass `asOfDate` into the legacy source builder**

When query asks `ProjectReportExportService` for source rows, construct `ProjectReportExportReqVO` with both `reportCode` and `asOfDate`. Filters remain applied by query after source generation until the domain source filters are migrated.

- [x] **Step 2: Add the dynamic Excel writer**

`ProjectReportExcelWriter` accepts `ProjectReportQueryRespVO` plus the original criteria. Build dynamic headers and rows from the result columns. Prefix every exported row with `报表名称`, `筛选条件`, `分组条件`, and `排序条件`; for an empty result, write one metadata-only row so an empty export cannot look like a successful data export.

Use `FastExcelFactory.write(response.getOutputStream()).head(head).sheet("数据").doWrite(rows)` and set response headers only after the workbook write succeeds, matching `ExcelUtils` failure behavior.

- [x] **Step 3: Make the controller export call query**

Replace the controller's direct `projectReportExportService.exportReport(reqVO)` call with:

```java
ProjectReportQueryRespVO result = projectReportQueryService.queryReport(reqVO.toQueryRequest());
projectReportExcelWriter.write(response, result, reqVO);
```

The old export service remains an internal legacy row source and old report codes remain recognized.

- [x] **Step 4: Update the PC export action**

Build the export request with the same `buildReportQueryRequest(...)` call used by query, using the current filters, grouping, sorting, and cutoff date. Change the button copy to `按当前条件导出`.

- [x] **Step 5: Checkpoint review**

Confirm from the diff that query and export both enter `ProjectReportQueryService.queryReport` and that no second filter/sort/group implementation exists in the Excel writer.

---

## Checkpoint 2: Thirteen domain reports and structured presentation

### Task 3: Add structured source fields without removing compatibility columns

**Files:**
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/report/vo/ProjectReportExportRowRespVO.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/report/ProjectReportExportServiceImpl.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/report/ProjectReportQueryServiceImpl.java`

- [x] **Step 1: Add non-Excel structured attributes**

Add `@ExcelIgnore private Map<String, Object> attributes = new LinkedHashMap<>();` to the legacy source row and a small `attributes(Object... keyValues)` helper in the source service.

- [x] **Step 2: Populate report-specific attributes**

Populate named fields while preserving existing generic properties and remarks:

- project execution: `status`, `progress_percent`, `plan_finish_date`, `project_count`;
- profit: `contract_amount`, `received_amount`, `total_cost_amount`, `profit_amount`, `profit_rate`;
- work hours: `work_hours`, `report_count`, `department_name`, `user_name`;
- material: `material_code`, `material_name`, `spec_model`, `unit`, `quantity`, `requisition_count`, `item_count`;
- expense/cost: `cost_type`, `source_type`, `amount`, `apply_count`, `ledger_count`, `share_percent`;
- receipt/customer: `receipt_date`, `customer_name`, `receipt_amount`, `receipt_count`;
- warning: `warning_level`, `warning_reason`, `current_stock`, `available_stock`, `safe_stock`, `stock_gap`;
- rework: `rework_count`, `active_count`, `completed_count`, `latest_status`, `rework_cost_amount`;
- production: `process_code`, `process_name`, `task_count`, `finished_task_count`, `completion_rate`, `report_count`, `work_hours`;
- snapshot: `period_start`, `period_end`, `reconstruction_mode`, `order_project_count`, `order_amount`, `approved_receipt_amount`, `approved_receipt_count`.

- [x] **Step 3: Expose attributes as row fields**

Merge attributes into each projected response row. `value(row, fieldCode)` must check the fixed compatibility readers first and then the attribute map, so supported report-specific filters and sorts do not parse `remark` strings.

### Task 4: Create the backend presentation registry

**Files:**
- Create: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/report/presentation/ProjectReportPresentationRegistry.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/report/vo/ProjectReportQueryRespVO.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/report/ProjectReportQueryServiceImpl.java`

- [x] **Step 1: Register the 13 visible reports**

Register these canonical PC entries and legacy aliases:

```text
project-progress  -> 项目执行总览 (aliases project-status, project-rank)
overdue-projects  -> 逾期项目
work-hours        -> 工时统计
capacity-stats    -> 工序生产统计
rework-stats      -> 返工质量分析
profit-rank       -> 项目利润分析
material          -> 领料分析
expense           -> 费用分析
cost-structure    -> 成本结构
warning-list      -> 库存预警
receipt-trend     -> 回款趋势
customer-trend    -> 客户回款分析
monthly-cutoff    -> 月度经营快照
```

Each definition declares its business name, description, result unit, summary metrics, and dimension-specific sections. The PC catalog exposes only meaningful filter/sort fields for that report; the backend continues to reject fields outside the explicit global report-field whitelist, preserving legacy callers.

- [x] **Step 2: Extend the response structure**

Add `description`, `totalLabel`, `summaryCards`, and `sections` to `ProjectReportQueryRespVO`. Each section has `sectionCode`, `title`, `columns`, `rows`, `total`, and `totalUnit`. Keep top-level `columns`, `rows`, and `total` for H5/legacy callers.

- [x] **Step 3: Partition mixed dimensions**

After filtering and stable sorting, let the registry separate project, department, person, material, type, source, status, and trend rows into titled sections. Summary rows are converted to summary cards and never appear inside detail tables.

- [x] **Step 4: Enforce stable sort**

Append deterministic tie breakers (`project_code`, `item_name`, `biz_date`) after user sorts so query and export order remains stable for equal metric values.

---

## Checkpoint 3: Split the PC page and apply the new information architecture

### Task 5: Create the deterministic PC catalog and criteria definitions

**Files:**
- Create: `yudao-ui/yudao-ui-admin-vue3/src/views/project/report/reportCatalog.mjs`
- Create: `yudao-ui/yudao-ui-admin-vue3/src/views/project/report/ReportDirectory.vue`
- Create: `yudao-ui/yudao-ui-admin-vue3/src/views/project/report/ReportCriteriaPanel.vue`

- [x] **Step 1: Mirror the 13-entry catalog**

Define the three categories `项目执行`, `生产质量`, `成本物料`, and `回款经营`; normalize underscore/hyphen legacy aliases; collapse the three project reports into the single `project-progress` entry. Do not delete definitions returned by the backend—only deduplicate their PC presentation.

- [x] **Step 2: Replace the generic field builder**

For each report expose only meaningful filters and sorts. Use typed controls: date range, cutoff date, project selector/text, enum select, and numeric comparisons. Keep `groupBy` restricted to the registry choices. Default current-month dates are applied only to reports whose source rows contain the required business date; unsupported date controls must not be shown.

- [x] **Step 3: Build the categorized directory**

Show report name and one-line purpose, never the internal code. The active report receives a restrained gold rail; categories encode business ownership rather than decorative numbering.

### Task 6: Render summaries and independent report sections

**Files:**
- Create: `yudao-ui/yudao-ui-admin-vue3/src/views/project/report/ReportResultPanel.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/report/index.vue`

- [x] **Step 1: Render the report contract**

Display the response description, 2–5 summary cards when available, and each response section as an independently titled table. Use the section's business total unit (`个项目`, `种物料`, `条明细`) instead of the generic `条`.

- [x] **Step 2: Keep formatting explicit**

Money uses two decimals, percentages include `%`, work hours include `小时`, empty values use `—`, and numeric zero remains `0`. Business identifiers remain one line with overflow tooltips.

- [x] **Step 3: Reduce the page container**

`index.vue` owns loading/error state and the single criteria object only. Catalog, criteria controls, and result rendering move into the three focused components. Preserve the current navy/gold design tokens and the unrelated permission/readability fixes already present in the dirty working tree.

- [x] **Step 4: Preserve visible failure states**

Query and export errors show the backend message when available. No success toast is emitted before a blob is received. Empty result and load failure remain distinct states.

---

## Checkpoint 4: Compatibility and verification

### Task 7: Update user-visible compatibility labels

**Files:**
- Modify only if the target hunk is conflict-free: `mobile-h5/src/views/AiInsightsPage.vue`
- Modify only if the target hunk is conflict-free: `yudao-ui/yudao-ui-admin-vue3/src/views/project/ai/dashboard.vue`
- Modify only if the target hunk is conflict-free: `yudao-ui/yudao-ui-admin-vue3/src/views/project/ai/components/AiSourceDrawer.vue`

- [x] **Step 1: Keep machine identifiers unchanged**

Retain underscore AI evidence keys and legacy hyphen API codes. Change display labels only: project progress/status/rank all describe `项目执行总览`; other old names use the 13 new user-facing names.

- [x] **Step 2: Skip conflicted hunks explicitly**

These files already contain unrelated user changes. If a label hunk overlaps, do not overwrite it; report the exact file and retain backend compatibility.

### Task 8: Verify without automated tests

**Files:**
- Modify: `docs/MANUAL_ACCEPTANCE_TASKS.md`

- [x] **Step 1: Static consistency scan**

Run `rg` checks confirming 13 visible definitions, query/export shared request construction, no export `{ reportCode }` shortcut, and no core detail fields parsed from remarks in the PC presentation.

- [x] **Step 2: Frontend module checks**

Use the running Vite server at `http://127.0.0.1:5173` to request the report page and each new component/module; every request must return HTTP 200 without a transform error.

- [x] **Step 3: Backend compilation**

Run the host Docker Maven tool with `-Dmaven.test.skip=true` and compile/package only the required project/server reactor. Record module counts, elapsed time, warnings, and exit code.

- [ ] **Step 4: Runtime comparison**

Deploy only the server image built from the reviewed task source. With an authenticated session, query one multi-section report using a filter and sort, export with the same criteria, and compare row set and order. If no credentials are available, leave this item explicitly pending user hand verification.

- [x] **Step 5: Update task status**

Set `MAT-068` to `已修复，待手验` only after source review, Vite checks, backend build, and deployment succeed. Otherwise record the exact remaining checkpoint and do not claim completion.

## Plan self-review

- Spec coverage: all 13 report names, multi-granularity sections, structured fields, shared criteria, query/export parity, legacy codes, error states, and verification gates are assigned to tasks.
- Placeholder scan: no `TBD`, deferred implementation placeholder, or unspecified test command remains.
- Type consistency: frontend and Java requests use `reportCode`, `filters`, `groupBy`, `sorts`, and `asOfDate`; response compatibility fields remain while `summaryCards` and `sections` are additive.
- Scope: no BI designer, database schema rewrite, business workflow change, or deletion of legacy APIs is included.
