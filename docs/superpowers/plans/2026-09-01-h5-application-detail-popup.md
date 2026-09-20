# H5 Application Detail Popup Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Show cost and material application details immediately in a viewport popup instead of appending them below the H5 list.

**Architecture:** Keep the existing cost/material detail data, retry handlers, approval trace component, and request-version isolation. Move the six render states into one Vant bottom popup and invalidate detail requests when it closes so stale responses cannot reopen or overwrite it.

**Tech Stack:** Vue 3 Composition API, Vant 4, TypeScript, Vitest source contracts.

---

### Task 1: Specify the popup behavior in the existing regression test

**Files:**
- Modify: `mobile-h5/tests/applyListPage.test.ts`

- [ ] **Step 1:** Add assertions that clicking cost/material detail opens `van-popup` immediately and renders loading/error/success inside it.
- [ ] **Step 2:** Assert close clears selected detail and invalidates the outstanding request while preserving list/filter state.
- [ ] **Step 3:** Do not execute the automated test; reserve `npm test -- --run mobile-h5/tests/applyListPage.test.ts` for later authorization.

### Task 2: Move details into the popup

**Files:**
- Modify: `mobile-h5/src/views/ApplyListPage.vue`

- [ ] **Step 1:** Add `detailPopupVisible` and `detailPopupType` state.
- [ ] **Step 2:** In `showCostDetail`/`showMaterialDetail`, open the popup before awaiting the API and display the matching loading state.
- [ ] **Step 3:** Wrap existing detail sections in:

```vue
<van-popup
  v-model:show="detailPopupVisible"
  class="application-detail-popup"
  position="bottom"
  round
  closeable
  teleport="body"
  :style="{ height: '90vh' }"
  @closed="closeDetailPopup"
>
  <div class="application-detail-popup__body">...</div>
</van-popup>
```

- [ ] **Step 4:** On close increment both request versions, clear loading/error/selected data, and leave list/filter/page state untouched.
- [ ] **Step 5:** Add popup scroll, safe-area, header, and narrow-screen styles without changing card actions.

### Task 3: Static verification

- [ ] **Step 1:** Parse the Vue SFC and TypeScript; expected zero syntax errors.
- [ ] **Step 2:** Request the H5 Vite module on port 5175; expected HTTP 200 JavaScript.
- [ ] **Step 3:** Run `git diff --check`; expected exit code 0.
- [ ] **Step 4:** Leave interaction acceptance to the user.

## Self-review

- Coverage: loading, failure retry, success, close, stale response, scroll preservation, and both application types are covered.
- Placeholder scan: no TBD/TODO steps.
- Type consistency: `detailPopupType` uses existing `ApplyTab` values `cost | material`.

