# Project AI Rule Thresholds Implementation Plan

> **For agentic workers:** Execute this plan inline in the current session. Do not create subagents.

**Goal:** Complete MAT-015-C's backend rule-configuration slice for tenant-scoped threshold rules with versions, deterministic validation, optimistic concurrency, lifecycle audit, and an idempotent migration.

**Architecture:** Reuse the existing `ProjectAiRuleDefDO`, mapper, service, controller, threshold policy, and project operation-log service. Add only the missing rule version and conditional persistence behavior; keep threshold decisions in Java and keep Qwen outside this slice. Convert delete to logical deletion and audit create/update/enable/disable/delete with immutable snapshots.

**Tech Stack:** Java/Spring Boot, MyBatis-Plus, MySQL-compatible SQL, JUnit 5, Mockito, H2 mapper tests, Maven.

---

### Task 1: Lock the missing lifecycle and validation behavior with tests

**Files:**
- Modify: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/ai/ProjectAiRuleServiceImplTest.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/ai/ProjectAiThresholdPolicyTest.java`

- [ ] Add failing tests for create/update audit snapshots, version increments, stale update rejection, logical delete, and non-integral inventory thresholds.
- [ ] Run the focused service tests and confirm the failures are caused by the missing version/audit/lifecycle behavior.

### Task 2: Add the versioned, tenant-safe rule persistence contract

**Files:**
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/dal/dataobject/ai/ProjectAiRuleDefDO.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/dal/mysql/ai/ProjectAiRuleDefMapper.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/ai/vo/ProjectAiRuleSaveReqVO.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/ai/vo/ProjectAiRuleRespVO.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/enums/ErrorCodeConstants.java`

- [ ] Add `version` and `expectedVersion` fields with initial version 1.
- [ ] Add mapper methods that update/delete only when `id`, current tenant, expected version, and non-deleted state match; increment the version on successful updates.
- [ ] Preserve MyBatis tenant/logic-delete behavior and fail closed on affected-row mismatches.

### Task 3: Implement minimal audited rule lifecycle and deterministic validation

**Files:**
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/ai/ProjectAiRuleServiceImpl.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/service/ai/ProjectAiRuleServiceImplTest.java`

- [ ] Make create/update/delete transactional and audit successful lifecycle actions with versioned before/after snapshots.
- [ ] Reject stale writes with the existing service error contract extended for rule version conflicts.
- [ ] Keep allowed threshold keys explicit and require inventory count thresholds to be positive integral values.
- [ ] Do not add responsibilities to `ProjectAiAnalysisServiceImpl.java` or call Qwen.

### Task 4: Add and wire the independent idempotent database migration

**Files:**
- Create: `db/project_ai_rule_migration_20260824.sql`
- Modify: `db/project_database_migrations.sql`
- Modify: `db/schema.sql`
- Modify: `db/project_erp_schema.sql`
- Modify: `db/seed.sql`
- Modify: `script/docker/Invoke-ProjectDatabase.ps1`
- Modify: `script/docker/docker-compose.yml`
- Modify: `script/docker/docker-compose.dev.yml`
- Create: `script/docker/tests/ProjectAiRuleMigrationContract.Tests.ps1`

- [ ] Add the version column and rule lifecycle indexes conditionally without changing existing tenant data/configuration.
- [ ] Wire the migration into the ordered migration entrypoint.
- [ ] Keep schema/seed definitions consistent with the runtime model and preserve operator-managed seed fields on rerun.
- [ ] Add a contract test that proves the migration is standalone, idempotent, tenant-scoped, and does not contain secrets or Qwen calls.

### Task 5: Verify and package the slice

**Files:**
- No additional production files.

- [ ] Run focused RED/GREEN service tests, mapper tests, migration contract tests, and project compile.
- [ ] Run the permitted isolated MySQL replay without touching shared DB/Docker/8080.
- [ ] Review Java production-file count (maximum six), diff scope, and preserved `.planning/`/`.vite/` state.
- [ ] Commit the candidate and report exact evidence and remaining manual API/UI/deployment boundaries.
