# Page Hint Cleanup and Hero Trail Fix Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Remove developer-facing sorting, pagination, query and server-source notes from every PC/H5 business page, while keeping real behavior unchanged and making all repeated PC hero trail dots fully visible.

**Architecture:** Work in two independent source groups: H5 visible-copy cleanup and PC visible-copy plus hero-trail correction. Remove only rendered implementation notes and selectors that become unused; preserve business prerequisites, errors, permissions, status labels, total counts, pagination components, API calls and query parameters. Finish with one repository-wide static review and task-table update.

**Tech Stack:** Vue 3 SFC, TypeScript, Element Plus, CSS/SCSS, Vitest/Node test source assertions, Git.

---

### Task 0: Mark the approved work active

**Files:**
- Modify: `docs/MANUAL_ACCEPTANCE_TASKS.md`

- [ ] **Step 1: Start `MAT-001` before editing source**

Change the existing row status from `待开发` to `开发中`. Keep the approved goal and acceptance boundary unchanged, and set the next step to the H5/PC source cleanup plus static code review.

- [ ] **Step 2: Review and commit the status transition**

Run:

```powershell
git diff -- docs/MANUAL_ACCEPTANCE_TASKS.md
git diff --check
```

Commit:

```powershell
git add docs/MANUAL_ACCEPTANCE_TASKS.md
git commit -m "docs(tasks): start page hint cleanup"
```

### Task 1: Remove H5 developer-facing implementation notes

**Files:**
- Modify: `mobile-h5/src/views/AcceptanceApplicationPage.vue`
- Modify: `mobile-h5/src/views/ApplyListPage.vue`
- Modify: `mobile-h5/src/views/AiInsightsPage.vue`
- Modify: `mobile-h5/src/views/ApprovalTaskListPage.vue`
- Modify: `mobile-h5/src/views/ContractListPage.vue`
- Modify: `mobile-h5/src/views/DeliverySignoffPage.vue`
- Modify: `mobile-h5/src/views/MyProcessPage.vue`
- Modify: `mobile-h5/src/views/ProductOutboundPage.vue`
- Modify: `mobile-h5/src/views/WorkReportListPage.vue`
- Modify: `mobile-h5/tests/acceptanceApplicationPage.test.ts`
- Modify: `mobile-h5/tests/contractPages.test.ts`
- Modify: `mobile-h5/tests/processAndWorkReportPages.test.ts`
- Modify: `mobile-h5/tests/outboundAndSignoffPages.test.ts`

- [ ] **Step 1: Delete rendered sorting, paging and server-query notes**

Remove complete visible nodes whose only purpose is implementation explanation, including these forms:

```vue
<p class="sort-note">服务端默认排序：...</p>
<p class="filter-sort-note">默认排序：...</p>
<p class="card-meta default-sort-note">默认按...（服务端）</p>
<span class="section-caption">服务端查询</span>
<span>按服务端返回顺序展示</span>
```

For mixed summary blocks, remove only the implementation-only child. If a summary block becomes empty, remove the whole block. Keep real count values and actions.

- [ ] **Step 2: Preserve business information that users need**

Keep eligibility, validation, authentication-derived fields, errors and operation consequences. For example, retain these concepts even when nearby technical notes are removed:

```text
工序完工并通过资格判断后才能申请验收。
本批数量必须等于合格数量与不合格数量之和。
报工人、部门根据当前登录账号确定，不可修改。
登记签收成功后进入质保阶段。
```

- [ ] **Step 3: Remove CSS that is now unreferenced**

For each modified SFC, search local template references before deleting selectors. Remove only selectors dedicated to deleted nodes, such as `.sort-note`, `.filter-sort-note` or `.default-sort-note`, when no template reference remains. Do not change card, pagination or responsive layout styles.

- [ ] **Step 4: Remove stale text-only test assertions**

Delete assertions that require removed copy, for example:

```ts
expect(wrapper.text()).toContain('服务端默认排序：...')
expect(wrapper.text()).toContain('默认排序：...')
expect(wrapper.text()).toContain('默认按签收记录 ID 倒序')
```

Do not remove assertions for API parameters, list order, totals, paging behavior, errors, permissions or actions. Per user instruction, do not execute tests or builds in this task.

- [ ] **Step 5: Review the H5 diff and commit**

Run:

```powershell
git diff -- mobile-h5/src/views mobile-h5/tests
git diff --check
```

Expected: only visible implementation-copy deletion, associated dead CSS/assertion cleanup, and no API or state changes.

Commit:

```powershell
git add mobile-h5/src/views/AcceptanceApplicationPage.vue mobile-h5/src/views/ApplyListPage.vue mobile-h5/src/views/AiInsightsPage.vue mobile-h5/src/views/ApprovalTaskListPage.vue mobile-h5/src/views/ContractListPage.vue mobile-h5/src/views/DeliverySignoffPage.vue mobile-h5/src/views/MyProcessPage.vue mobile-h5/src/views/ProductOutboundPage.vue mobile-h5/src/views/WorkReportListPage.vue mobile-h5/tests/acceptanceApplicationPage.test.ts mobile-h5/tests/contractPages.test.ts mobile-h5/tests/processAndWorkReportPages.test.ts mobile-h5/tests/outboundAndSignoffPages.test.ts
git commit -m "fix(h5): remove implementation hints"
```

### Task 2: Remove PC implementation notes and fix every clipped hero trail

**Files:**
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/ai/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/ai/components/AiSourceDrawer.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/contract/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/costLedger/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/deliverySignoff/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/dispatchHistory/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/material/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/issue/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/vendor/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/PlanApprovalDetailDialog.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/process/handover/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/processTask/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptance/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/report/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/reworkRecord/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/warranty/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/workReport/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/tests/project/o7-pc-contract-page.test.mjs`
- Modify: `yudao-ui/yudao-ui-admin-vue3/tests/project/o7-pc-plan-approval.test.mjs`
- Modify: `yudao-ui/yudao-ui-admin-vue3/tests/project/o7-pc-product-outbound.test.mjs`
- Modify: `yudao-ui/yudao-ui-admin-vue3/tests/project/o7-project-base-page.test.mjs`

- [ ] **Step 1: Delete PC rendered implementation notes**

Remove only visible nodes that explain sorting, paging, server query/source or local non-reordering, including header context blocks, filter notes, list notes and pagination captions. Typical removals are:

```vue
<div><span>默认排序</span><strong>项目 ID 倒序</strong><small>分页由服务端返回</small></div>
<span>服务端默认排序：发生日期倒序、ID 倒序；分页由服务端返回，当前页不做本地重排。</span>
<small>服务端分页</small>
<p>默认按服务端返回顺序展示...</p>
```

Keep total values and `Pagination` components. If a pagination wrapper contains both a note and the component, delete only the note:

```vue
<div class="material-pagination">
  <Pagination ... />
</div>
```

- [ ] **Step 2: Remove source/status implementation labels without deleting real business state**

Delete labels such as “状态以服务端返回为准”, “状态动作以服务端结果为准” or “服务端状态” when they only describe implementation provenance. Keep the actual rendered status value, legal-action buttons, validation errors and business rules.

Do not remove safety or business meaning such as encrypted-secret handling, immutable audit meaning, list failure retention, eligibility or workflow constraints.

- [ ] **Step 3: Move all repeated hero trails into the safe area**

In the 22 matching project pages, change only the trail container position:

```css
/* before */
.page-hero__trail { bottom: 0; }

/* after */
.page-hero__trail { bottom: 8px; }
```

Apply the equivalent one-property change to each page-specific `*__trail` selector in:

```text
ai/index.vue
ai/rule/index.vue
base/index.vue
contract/index.vue
costApply/index.vue
deliverySignoff/index.vue
dispatchHistory/index.vue
material/index.vue
material/inbound/index.vue
materialRequisition/index.vue
outsourcing/issue/index.vue
outsourcing/order/index.vue
outsourcing/receipt/index.vue
outsourcing/reconciliation/index.vue
outsourcing/vendor/index.vue
processTask/index.vue
productOutbound/index.vue
report/index.vue
reworkRecord/index.vue
stockLedger/index.vue
warranty/index.vue
workReport/index.vue
```

Keep `overflow: hidden`, circle size, circle relative offset, line width and responsive behavior unchanged.

- [ ] **Step 4: Remove dead local CSS and stale PC text assertions**

Remove selectors that become unreferenced after DOM deletion. Remove only test assertions that demand deleted copy:

```js
assert.match(collectText(mounted.root), /服务端默认排序/)
assert.match(collectText(mounted.root), /最新创建优先/)
```

Preserve tests and production code that prove request parameters, default backend ordering, list totals, pagination, Long IDs, errors or state actions. Per user instruction, do not execute tests or builds.

- [ ] **Step 5: Review the PC diff and commit**

Run:

```powershell
git diff -- yudao-ui/yudao-ui-admin-vue3/src/views/project yudao-ui/yudao-ui-admin-vue3/tests/project
git diff --check
```

Expected: visible implementation-copy deletion, dead style/assertion cleanup, and exactly the repeated `bottom: 0` to `bottom: 8px` trail changes; no API, state, route or data-model changes.

Commit all reviewed files explicitly with:

```powershell
git add yudao-ui/yudao-ui-admin-vue3/src/views/project/ai/index.vue yudao-ui/yudao-ui-admin-vue3/src/views/project/ai/components/AiSourceDrawer.vue yudao-ui/yudao-ui-admin-vue3/src/views/project/base/index.vue yudao-ui/yudao-ui-admin-vue3/src/views/project/contract/index.vue yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/index.vue yudao-ui/yudao-ui-admin-vue3/src/views/project/costLedger/index.vue yudao-ui/yudao-ui-admin-vue3/src/views/project/deliverySignoff/index.vue yudao-ui/yudao-ui-admin-vue3/src/views/project/dispatchHistory/index.vue yudao-ui/yudao-ui-admin-vue3/src/views/project/material/index.vue yudao-ui/yudao-ui-admin-vue3/src/views/project/material/inbound/index.vue yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/index.vue yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/issue/index.vue yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/order/index.vue yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/receipt/index.vue yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/reconciliation/index.vue yudao-ui/yudao-ui-admin-vue3/src/views/project/outsourcing/vendor/index.vue yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/index.vue yudao-ui/yudao-ui-admin-vue3/src/views/project/planApproval/PlanApprovalDetailDialog.vue yudao-ui/yudao-ui-admin-vue3/src/views/project/process/handover/index.vue yudao-ui/yudao-ui-admin-vue3/src/views/project/processTask/index.vue yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/index.vue yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptance/index.vue yudao-ui/yudao-ui-admin-vue3/src/views/project/quality/acceptanceApplication/index.vue yudao-ui/yudao-ui-admin-vue3/src/views/project/report/index.vue yudao-ui/yudao-ui-admin-vue3/src/views/project/reworkRecord/index.vue yudao-ui/yudao-ui-admin-vue3/src/views/project/stockLedger/index.vue yudao-ui/yudao-ui-admin-vue3/src/views/project/warranty/index.vue yudao-ui/yudao-ui-admin-vue3/src/views/project/workReport/index.vue yudao-ui/yudao-ui-admin-vue3/tests/project/o7-pc-contract-page.test.mjs yudao-ui/yudao-ui-admin-vue3/tests/project/o7-pc-plan-approval.test.mjs yudao-ui/yudao-ui-admin-vue3/tests/project/o7-pc-product-outbound.test.mjs yudao-ui/yudao-ui-admin-vue3/tests/project/o7-project-base-page.test.mjs
git commit -m "fix(pc): remove implementation hints and reveal hero trails"
```

### Task 3: Repository-wide static audit and task closure

**Files:**
- Modify: `docs/MANUAL_ACCEPTANCE_TASKS.md`

- [ ] **Step 1: Rescan visible source for forbidden implementation notes**

Run:

```powershell
rg -n --glob '*.vue' '默认排序|服务端默认排序|分页由服务端返回|分页结果由服务端返回|默认按.*服务端|按服务端.*顺序|当前页不做本地重排|当前页面不做本地排序|服务端查询' yudao-ui/yudao-ui-admin-vue3/src/views/project mobile-h5/src/views
```

Expected: no rendered implementation-only matches. Any remaining “服务端” match must be inspected and retained only when it communicates a business prerequisite, error, security guarantee or state rule.

- [ ] **Step 2: Confirm every repeated trail uses the safe offset**

Run:

```powershell
rg -n -U -P --glob '*.vue' '\.[A-Za-z0-9_-]+__trail\s*\{[^{}]*bottom:\s*0(?:px)?\s*;' yudao-ui/yudao-ui-admin-vue3/src/views/project
rg -n -U -P --glob '*.vue' '\.[A-Za-z0-9_-]+__trail\s*\{[^{}]*bottom:\s*8px\s*;' yudao-ui/yudao-ui-admin-vue3/src/views/project
```

Expected: zero unsafe `bottom: 0` matches and 22 safe `bottom: 8px` matches. The already-safe dashboard trail remains at `bottom: 13px` and is outside this 22-page fix count. The material requisition page uses the equivalent `.business-trail` selector rather than a `*__trail` name and must be counted explicitly.

- [ ] **Step 3: Perform static change-scope review**

Run:

```powershell
git diff --check
git status --short
git diff --stat
```

Expected: only `MAT-001` frontend source/tests and the task table are modified; `.planning/` and `.vite/` remain untouched. Do not run tests, builds, Docker rebuilds or deployment.

- [ ] **Step 4: Update and commit the task table**

Change `MAT-001` from `开发中` to `已完成` only after the static audit passes. Record the number of visible hints removed, the 22 trail fixes, preserved behavior boundary and the fact that no tests/build/deployment were run.

Commit:

```powershell
git add docs/MANUAL_ACCEPTANCE_TASKS.md
git commit -m "docs(tasks): close page hint cleanup"
```
