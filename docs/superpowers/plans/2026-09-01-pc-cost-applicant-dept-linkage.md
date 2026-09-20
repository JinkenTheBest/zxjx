# PC Cost Applicant Department Linkage Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace raw applicant/dept IDs in the PC cost application form with a searchable applicant selector and automatically linked read-only department name.

**Architecture:** Reuse the existing `ApplicantDeptFields` component already used by material requisitions. Keep the cost request DTO and Long-string normalization unchanged; create/update allow selection, while change mode preserves and disables the original ownership.

**Tech Stack:** Vue 3, Element Plus, TypeScript, existing system simple user/dept APIs.

---

### Task 1: Add the form contract

**Files:**
- Modify: the existing PC cost-apply form test under `yudao-ui/yudao-ui-admin-vue3/tests/project`

- [ ] **Step 1:** Assert `CostApplyForm.vue` imports `ApplicantDeptFields`.
- [ ] **Step 2:** Assert the component binds both values and is disabled in change mode:

```vue
<ApplicantDeptFields
  v-model:user-id="formData.applicantUserId"
  v-model:dept-id="formData.applicantDeptId"
  :disabled="formMode === 'change'"
/>
```

- [ ] **Step 3:** Assert raw labels “申请人用户 ID” and “申请部门 ID” no longer exist.
- [ ] **Step 4:** Do not execute the automated test; reserve it for later authorization.

### Task 2: Reuse the linkage component

**Files:**
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/costApply/CostApplyForm.vue`

- [ ] **Step 1:** Import `ApplicantDeptFields` from `@/components/ApplicantDeptFields/index.vue`.
- [ ] **Step 2:** Replace the two raw `el-form-item` ID inputs with the shared component.
- [ ] **Step 3:** Keep validation rules, payload normalization, edit loading, and change-mode values unchanged.
- [ ] **Step 4:** Verify selecting a user emits its department ID, clearing the user clears the department, and a user without a department leaves a visible validation failure.

### Task 3: Static verification

- [ ] **Step 1:** Run targeted ESLint on the form and shared component; expected zero errors.
- [ ] **Step 2:** Request the PC Vite modules on the configured dev port; expected HTTP 200 JavaScript.
- [ ] **Step 3:** Run `git diff --check`; expected exit code 0.
- [ ] **Step 4:** Leave create/update/change business saving to the user.

## Self-review

- Coverage: searchable name, automatic department, clear behavior, edit preservation, change-mode lock, and unchanged IDs are included.
- Placeholder scan: no TBD/TODO steps.
- Type consistency: existing `applicantUserId` and `applicantDeptId` string fields are reused end-to-end.

