# Cost Ledger Labor Hours Display Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Display work-report labor hours separately from monetary cost in the PC cost ledger.

**Architecture:** Reuse the existing backend `workHours` response field. Extend only the frontend response type and render amount/work-hours with deterministic row rules; do not calculate labor cost or alter aggregation.

**Tech Stack:** Vue 3, TypeScript, Element Plus, Vite

---

### Task 1: Register MAT-065

**Files:**
- Modify: `docs/MANUAL_ACCEPTANCE_TASKS.md`

- [x] **Step 1: Add the confirmed manual-acceptance item**

Add `MAT-065` with status `实施中`, describing the missing `workHours` rendering and the confirmed amount-display rule.

- [x] **Step 2: Verify the unique task ID**

Run: `rg -n "MAT-065" docs/MANUAL_ACCEPTANCE_TASKS.md`

Expected: exactly one task row and one execution-order reference.

### Task 2: Add labor-hours rendering

**Files:**
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/api/project/costLedger/index.ts`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/costLedger/index.vue`

- [x] **Step 1: Extend the response type**

Add the backend field without changing existing fields:

```ts
amount: string
workHours?: string
occurDate: string
```

- [x] **Step 2: Render monetary amount by row semantics**

For `sourceType === 'work_report' && costType === 'labor'`, render `—`; otherwise retain `row.amount ?? '—'`.

- [x] **Step 3: Add the work-hours column**

Add a right-aligned column after amount. Labor work-report rows with a non-null/non-empty `workHours` render `${row.workHours} 小时`; all other rows render `—`.

- [x] **Step 4: Verify source and Vite modules**

Run `git diff --check` on both files, then request the API and page source modules from `http://127.0.0.1:5173`.

Expected: no whitespace errors and both module requests return HTTP 200.

- [x] **Step 5: Update MAT-065**

Set status to `已修复，待手验` and record the exact Vite verification. Do not claim browser data verification without a logged-in page.

### Testing exception

`docs/MANUAL_ACCEPTANCE_TASKS.md` explicitly forbids automated tests for these manual-acceptance fixes. The user confirmed direct implementation. Therefore no failing automated test, build, or production bundle is created; source assertions, diff checks, and Vite module loading are the permitted verification.
