# Delivery Signoff Outbound Select Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace manual outbound-ID entry in the PC delivery-signoff form with a project-scoped outbound-number selector.

**Architecture:** Reuse the existing product-outbound page API. The form fetches all confirmed and delivered rows for the selected project with bounded pagination, displays outbound numbers, stores IDs, guards against stale async responses, and leaves final eligibility enforcement to the backend.

**Tech Stack:** Vue 3, TypeScript, Element Plus, Vite

---

### Task 1: Register MAT-066

**Files:**
- Modify: `docs/MANUAL_ACCEPTANCE_TASKS.md`

- [x] **Step 1: Add the confirmed manual-acceptance item**

Add `MAT-066` with status `待实施`, then move it to `实施中` only after MAT-065 is independently verified.

- [x] **Step 2: Verify the unique task ID**

Run: `rg -n "MAT-066" docs/MANUAL_ACCEPTANCE_TASKS.md`

Expected: exactly one task row and one execution-order reference.

### Task 2: Replace the ID input with a selector

**Files:**
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/deliverySignoff/DeliverySignoffForm.vue`
- Reuse: `yudao-ui/yudao-ui-admin-vue3/src/api/project/productOutbound/index.ts`

- [x] **Step 1: Import the existing outbound API and types**

Import `ProjectProductOutboundApi`, `ProjectProductOutboundVO`, and the existing `normalizePositiveLong` helper. Do not alter the outbound API file.

- [x] **Step 2: Render the selector**

Replace the input with a clearable/filterable `el-select`, label it `出库单`, disable it until a project is selected, show loading state, render outbound number plus outbound date, and retain `option.id` as the value.

- [x] **Step 3: Implement bounded project-scoped loading**

Fetch both `confirmed` and `delivered` statuses with `pageSize: 100`, continuing until each reported total is loaded or an empty page is returned. Limit each status to 100 pages and throw a visible error if exceeded. Normalize IDs, deduplicate, and sort by date descending then outbound number.

- [x] **Step 4: Guard form state**

On project change, clear `outboundId`, clear its validation, and load fresh options. Use a monotonically increasing request version so a stale request cannot overwrite newer project options. On edit/open, load the options after assigning the current project and outbound IDs.

- [x] **Step 5: Handle errors visibly**

Store a field-level load message, show it below the selector with a retry button, and preserve all unrelated form fields. Update validation wording to `请选择出库单`.

- [x] **Step 6: Verify source and Vite modules**

Run `git diff --check` on the form, assert the manual input attributes are gone and the selector/API imports are present, then request the form and API source modules from `http://127.0.0.1:5173`.

Expected: no whitespace errors, source assertions pass, and both module requests return HTTP 200.

- [x] **Step 7: Update MAT-066**

Set status to `已修复，待手验` and record the exact Vite verification. Do not claim logged-in interaction verification unless it was performed.

### Testing exception

`docs/MANUAL_ACCEPTANCE_TASKS.md` explicitly forbids automated tests for these manual-acceptance fixes. The user confirmed direct implementation. Therefore no failing automated test, build, or production bundle is created; source assertions, diff checks, and Vite module loading are the permitted verification.
