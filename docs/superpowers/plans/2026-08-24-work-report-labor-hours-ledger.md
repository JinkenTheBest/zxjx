# Work Report Labor Hours Ledger Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Record work-report labor hours as a quantity in the cost ledger while keeping monetary amount zero and inventory unchanged.

**Architecture:** Extend the work-report and cost-ledger schemas with dedicated decimal quantity columns. Keep synchronization inside the cost-ledger domain service; the work-report service invokes that service in its existing transaction and never accesses the ledger mapper directly.

**Tech Stack:** Java 8, Spring transactions, MyBatis-Plus, MySQL 8.4, Maven/JUnit/Mockito, PowerShell database migration tests.

---

### Task 1: Replace the rejected monetary mapping with quantity contracts

**Files:**
- Modify: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/report/ProjectWorkReportServiceImplTest.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/cost/ProjectCostLedgerPostingServiceImplTest.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/report/ProjectWorkReportOperationLogMySqlIT.java`

- [ ] Add a failing service test proving a work report delegates `workReportId`, `projectId`, `workHours`, date and idempotency key to the cost-ledger service without passing `workHours` as `amount`.
- [ ] Add a failing ledger test proving labor rows require `amount=0.00` and positive `workHours`, while non-labor rows reject non-null `workHours`.
- [ ] Add a failing MySQL integration assertion proving create/replay/update leave exactly one labor row, preserve the decimal work-hours value, keep summed amount unchanged and create zero stock-ledger rows.
- [ ] Run the targeted tests and retain the expected failures caused by the missing `work_hours` contract and the rejected `amount=workHours` implementation.

### Task 2: Add replay-safe database columns

**Files:**
- Modify: `db/schema.sql`
- Modify: `db/project_erp_schema.sql`
- Modify: `db/project_database_migrations.sql`
- Modify: `script/docker/Invoke-ProjectDatabase.ps1`
- Modify: `script/docker/docker-compose.yml`
- Modify: `script/docker/docker-compose.dev.yml`
- Create: `db/project_work_report_completed_qty_migration_20260822.sql`
- Create: `db/project_cost_ledger_work_hours_migration_20260824.sql`
- Create or modify: `script/docker/tests/ProjectWorkReportLaborHoursMigration.Tests.ps1`

- [ ] Define `project_work_report.completed_qty DECIMAL(18,4) NULL` and `project_cost_ledger.work_hours DECIMAL(18,4) NULL` in both authoritative schemas.
- [ ] Implement idempotent, fail-loud migrations that create missing columns, reject incompatible shapes and remove temporary routines on success or failure.
- [ ] Wire both migrations exactly once into Invoke, ordered migrations and both read-only Compose mounts.
- [ ] Run static RED before wiring, then isolated MySQL first/replay/concurrent migration GREEN with final routine and task-resource counts equal to zero.

### Task 3: Implement the bounded labor-hours ledger service

**Files:**
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/dal/dataobject/cost/ProjectCostLedgerDO.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/ledger/vo/ProjectCostLedgerRespVO.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/cost/ProjectCostLedgerPostReqDTO.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/cost/ProjectCostLedgerPostingService.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/cost/ProjectCostLedgerPostingServiceImpl.java`

- [ ] Add nullable `workHours` to the DO, response and posting request.
- [ ] Add one explicit labor-hours synchronization method that owns select/insert/update and enforces `source_type=work_report`, `cost_type=labor`, `amount=0.00`, positive work hours and `work_report:<id>` idempotency.
- [ ] Preserve existing outsourcing amount posting behavior and reject mixed monetary/quantity payloads.
- [ ] Run the ledger unit tests until all monetary and labor quantity cases pass.

### Task 4: Connect completed quantity and labor hours to work reports

**Files:**
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/mobile/vo/ProjectMobileWorkReportCreateReqVO.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/report/vo/ProjectWorkReportSaveReqVO.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/report/vo/ProjectWorkReportRespVO.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/dal/dataobject/report/ProjectWorkReportDO.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/report/ProjectWorkReportServiceImpl.java`

- [ ] Add `completedQty` with non-negative, four-decimal validation and include it in idempotency equality.
- [ ] Replace all direct cost-ledger mapper access in the rejected candidate with the cost-ledger service call.
- [ ] Invoke labor-hours synchronization after the report ID exists and before progress/log transaction completion for both create and update.
- [ ] Run report service, controller, mobile, operation-log MySQL IT and compile checks.

### Task 5: Final verification and single candidate commit

- [ ] Run targeted report and ledger tests with exact test/failure counts.
- [ ] Run isolated MySQL migration replay and Spring/MyBatis integration tests.
- [ ] Verify cost amount sum is unchanged, labor `work_hours` is exact, duplicate row count is one, and stock-ledger write count is zero.
- [ ] Run `mvn -o -pl :yudao-module-project-biz -am -DskipTests compile` in the repository Docker Maven environment.
- [ ] Run `git diff --check`, stage only MAT-006-B files and create one follow-up commit without rewriting the rejected candidate.
