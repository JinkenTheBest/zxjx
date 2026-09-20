# Project Opened Default Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Remove the project draft stage so new and existing projects start at `opened` and can enter technical preparation normally.

**Architecture:** Keep lifecycle transitions unchanged. Change project creation/default persistence to `opened`, remove the PC draft option, and add one idempotent ordered MySQL migration that changes the column default and upgrades existing draft rows.

**Tech Stack:** Vue 3, TypeScript, Spring Boot 2.7, Java 8, MyBatis Plus, MySQL 8, Docker Compose.

---

### Task 1: Register the confirmed work

**Files:**
- Modify: `docs/MANUAL_ACCEPTANCE_TASKS.md`

- [x] Add `MAT-005`, covering opened-by-default behavior, existing draft migration, and no lifecycle bypass.

### Task 2: Change application defaults

**Files:**
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/api/project/base/index.ts`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/service/project/ProjectBaseServiceImpl.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/project/vo/ProjectBaseSaveReqVO.java`

- [x] Remove the `{ label: '草稿', value: 'draft' }` PC option.
- [x] Submit `status: 'opened'` for project creation and update the TypeScript request literal type.
- [x] Persist `ProjectMainStatusEnum.OPENED` in `createProject` regardless of caller input.
- [x] Update API schema examples from `draft` to `opened`.

### Task 3: Synchronize database authority and existing data

**Files:**
- Modify: `db/schema.sql`
- Modify: `db/project_erp_schema.sql`
- Create: `db/project_opened_default_migration_20260828.sql`
- Modify: `db/project_database_migrations.sql`
- Modify: `script/docker/Invoke-ProjectDatabase.ps1`
- Modify: `script/docker/docker-compose.yml`
- Modify: `script/docker/docker-compose.dev.yml`

- [x] Change only the `project_base.status` default from `draft` to `opened` in both schema authorities.
- [x] Add an idempotent migration:

```sql
ALTER TABLE `project_base`
  MODIFY COLUMN `status` VARCHAR(50) NOT NULL DEFAULT 'opened' COMMENT '项目状态';
UPDATE `project_base`
SET `status` = 'opened'
WHERE `status` = 'draft';
```

- [x] Register and mount the migration in the ordered database entry, PowerShell runner, and both Compose database-init services.
- [x] Apply only this migration to the running local MySQL using the container's existing credentials without printing them.
- [x] Query aggregate status counts only and confirm no `draft` project remains.

### Task 4: Static review and commit

**Files:**
- Modify: `docs/MANUAL_ACCEPTANCE_TASKS.md`

- [x] Run fixed-string checks for remaining project-specific `draft` defaults/options.
- [x] Run `git diff --check` and inspect the exact changed-file list.
- [x] Mark `MAT-005` as `待部署`, with explicit note that build and automated tests were not run by user instruction.
- [x] Commit only the implementation, migration, plan, and task-table files; leave `.planning/` and `.vite/` untouched.
