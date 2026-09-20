# H5 Permission Application Entries Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 让 H5 首页按当前账号已有权限显示验收申请与外协申请入口，并补齐与 PC 字段一致的外协申请表单。

**Architecture:** 首页只负责权限到入口的确定性映射，路由守卫负责直接 URL 的权限校验。外协入口通过独立 API 适配文件复用现有计划审批接口，计划类型与 PC 一样由申请人填写，不修改后端领域逻辑。

**Tech Stack:** Vue 3、TypeScript、Vant、Vue Router、现有 Axios 请求封装

---

### Task 1: 登记手动验收项

**Files:**
- Modify: `docs/MANUAL_ACCEPTANCE_TASKS.md`

- [x] 新增未占用的 `MAT-*`，记录 H5 已有权限未映射申请入口的问题和禁止自动测试要求。

### Task 2: 增加计划审批 H5 API 适配

**Files:**
- Create: `mobile-h5/src/api/mobilePlanApproval.ts`

- [x] 定义与 PC 保存请求一致的字段类型。
- [x] 封装 `/project/plan-approval/create`、`/update`、`/submit` 和 `/infra/file/upload`。

### Task 3: 增加外协申请页面

**Files:**
- Create: `mobile-h5/src/views/OutsourcingApplicationPage.vue`

- [x] 复用 `ProjectSelectField`、`FileUploadField` 和 `CustomFieldsEditor`。
- [x] 展示 PC 同字段，计划类型由申请人填写且按原值提交。
- [x] 显式校验项目、来源 Long、金额格式、附件状态和自定义字段。
- [x] 提供保存草稿和提交审批，所有失败必须在页面显示。

### Task 4: 映射首页入口与路由权限

**Files:**
- Modify: `mobile-h5/src/views/HomePage.vue`
- Modify: `mobile-h5/src/router/index.ts`

- [x] 映射两个创建权限到对应入口与路由，并补充无权限回跳中文名称。

### Task 5: 静态复核并交给用户手验

**Files:**
- Modify: `docs/MANUAL_ACCEPTANCE_TASKS.md`

- [x] 只检查目标差异和 `git diff --check`；不运行测试、构建或部署。
- [x] 更新任务状态为“已修复，待手验”。
