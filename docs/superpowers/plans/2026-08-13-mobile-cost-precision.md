# Mobile Cost Apply Exact Numeric Contract Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Preserve positive project IDs and `DECIMAL(18,2)` cost amounts exactly from H5 input through JSON request, backend validation, response, and list display.

**Architecture:** The browser keeps numeric text as canonical strings and never performs floating-point conversion. Java/Jackson binds those strings to `Long` and `BigDecimal`, validates the database shape before business code, and returns the existing mixed Long/string plus decimal-string response contract. Work is split into a mobile package, a backend request-contract package, and deployment/E3.

**Tech Stack:** Vue 3, Vant 4, TypeScript, Vitest, Axios, Java 8, Jackson, Bean Validation, JUnit 5, MySQL `BIGINT` and `DECIMAL(18,2)`.

---

## Constraints

- First delivery covers only H5 cost applications.
- Do not use `Number`, `parseInt`, `parseFloat`, `BigInt` JSON values, `v-model.number`, or `type="number"` in the exact-input path.
- Do not change database numeric types or serialize Java domain amounts as database text.
- Do not touch material requisition, inventory, contract, PC, AI, or unrelated form contracts.
- The mobile package and backend package use disjoint write sets and may run in parallel only when their fixed sessions are otherwise free. Each package returns for coordination review before E3.

### Task 1: H5 exact cost request and display (`FE-P2-001-R1-A`)

**Files:**
- Modify: `mobile-h5/src/api/mobileApply.ts`
- Modify: `mobile-h5/src/views/CostApplyFormPage.vue`
- Modify: `mobile-h5/src/views/ApplyListPage.vue`
- Test: `mobile-h5/tests/applyFormAndApprovalActions.test.ts`
- Test: `mobile-h5/tests/mobileApplyApi.test.ts`
- Test: `mobile-h5/tests/applyListPage.test.ts`

- [ ] **Step 1: Write failing form tests**

Add a valid case that enters `0009007199254740993` and `0.10`, submits once, and requires this exact payload:

```ts
expect(mocks.createCostApply).toHaveBeenCalledWith(expect.objectContaining({
  projectId: '9007199254740993',
  amount: '0.10'
}))
```

Add table-driven invalid cases for project IDs `0`, `-1`, `20.5`, `1e3`, and `9223372036854775808`, and amounts `0`, `-1`, `.10`, `1.`, `1.001`, `1e2`, and `10000000000000000.00`. Each case must assert the field error and `createCostApply` call count remains zero.

- [ ] **Step 2: Write failing API and display tests**

Change the API test payload to exact strings and assert no conversion occurs. Add list assertions for `0.10` and `9999999999999999.99` rendering as `0.10 元` and `9999999999999999.99 元`.

- [ ] **Step 3: Run the RED**

Run:

```powershell
Set-Location mobile-h5
npm test -- --run tests/applyFormAndApprovalActions.test.ts tests/mobileApplyApi.test.ts tests/applyListPage.test.ts
```

Expected: failures show the current `v-model.number`, numeric request type, or `Number(...).toFixed(2)` changed the required contract. A test-fixture error is not an acceptable RED.

- [ ] **Step 4: Implement the exact request contract**

In `mobileApply.ts`, use:

```ts
export type ApiId = string | number

export interface CostApplyCreateReq {
  applyNo: string
  projectId: string
  costType: string
  amount: string
  occurDate: string
  description?: string
  aiRiskLevel?: string
  customData?: Record<string, unknown>
}

export interface CostApply extends Omit<CostApplyCreateReq, 'projectId'> {
  id: ApiId
  projectId: ApiId
  // keep the existing optional response fields, with Long identifiers using ApiId
}
```

Make cost get/submit/version-chain accept `ApiId` and create return `ApiId`. Leave material and approval types unchanged.

- [ ] **Step 5: Implement string-only form validation**

Store both fields as strings. Normalize positive Long values by digit validation, leading-zero removal, and length/lexicographic comparison against `9223372036854775807`. Normalize amounts by decimal-string parsing, positive-value inspection, 16-integer-digit limit, and 2-fractional-digit limit. Call `createCostApply` only with the two canonical strings. Preserve the existing submission lock and backend-error retry behavior.

- [ ] **Step 6: Implement exact list formatting**

Replace `Number(item.amount || 0).toFixed(2)` with string formatting. For a valid non-negative decimal string, preserve the integer and existing one/two fractional digits while padding only the missing display digits; never round. If a server value violates the decimal contract, return `String(value)` unchanged so the failure is visible.

- [ ] **Step 7: Run GREEN and full H5 gates**

Run:

```powershell
Set-Location mobile-h5
npm test -- --run tests/applyFormAndApprovalActions.test.ts tests/mobileApplyApi.test.ts tests/applyListPage.test.ts
npm test -- --run
npm run build
```

Expected: all targeted and full H5 tests pass and the production build exits 0. Review the built/request path to ensure no prohibited conversion remains.

- [ ] **Step 8: Commit the mobile package**

Stage only the six listed files and create one commit:

```powershell
git add mobile-h5/src/api/mobileApply.ts mobile-h5/src/views/CostApplyFormPage.vue mobile-h5/src/views/ApplyListPage.vue mobile-h5/tests/applyFormAndApprovalActions.test.ts mobile-h5/tests/mobileApplyApi.test.ts mobile-h5/tests/applyListPage.test.ts
git commit -m "fix(mobile): preserve cost numeric precision"
```

### Task 2: Backend mobile request validation (`FE-P2-001-R1-B`)

**Files:**
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/mobile/vo/ProjectMobileCostApplyCreateReqVO.java`
- Test: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/controller/admin/mobile/ProjectMobileCostApplyRequestContractTest.java`

- [ ] **Step 1: Write the JSON/validation RED**

Use the configured Jackson/Bean Validation contract to deserialize:

```json
{"applyNo":"FE-P2-001","projectId":"9007199254740993","costType":"transport","amount":"0.10","occurDate":"2026-08-13"}
```

Assert `projectId` equals `9007199254740993L`, `amount.equals(new BigDecimal("0.10"))`, and scale is 2. Add validation failures for zero/negative project ID, zero/negative amount, `1.001`, and `10000000000000000.00`.

- [ ] **Step 2: Run the RED**

Run:

```powershell
docker compose -f script/docker/docker-compose.dev.yml --profile tools run --rm -T maven mvn -o -pl :yudao-module-project-biz '-Dtest=ProjectMobileCostApplyRequestContractTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
```

Expected: exact string deserialization succeeds, while current validation fails to reject one or more invalid decimal/range cases.

- [ ] **Step 3: Add the minimal Bean Validation contract**

Add `@Positive` to `projectId`, and add both `@DecimalMin(value = "0.01")` and `@Digits(integer = 16, fraction = 2)` to `amount`, with explicit mobile request messages. Do not change the service or database types.

- [ ] **Step 4: Run GREEN and compile**

Run the request-contract test, `ProjectMobileApplyControllerTest`, and project-biz compile. Expected: all selected tests pass and compile exits 0.

- [ ] **Step 5: Commit the backend package**

Stage only the VO and the new contract test, then commit with `fix(project): validate mobile cost precision`.

### Task 3: Coordination integration and deployment

- [ ] Review each target commit for exact scope, code quality, test realism, and absence of `Number` conversion in the cost path.
- [ ] Re-run the target H5 tests/build and backend tests/compile on the integrated main worktree.
- [ ] Build and replace only the local server/nginx application containers; record source revision, image digest, health, and unchanged MySQL/Redis/pgvector identities.

### Task 4: Real API and H5 E3

- [ ] Enable the approved test tenant through the formal bootstrap workflow and log in with an independent normal H5 account.
- [ ] Enter project ID `9007199254740993` and amount `0.10`; capture the same-page create request body and assert both JSON fields are exact strings. A missing-project business error is acceptable for this wire check and must remain visible with the form retained.
- [ ] Create a real disposable project, submit an exact amount such as `9999999999999999.99` only if its business constraints allow it, query the saved cost application, and assert the response/display is identical. If the business cap rejects that amount, use the highest formally accepted fixture and retain the wire-level maximum test separately.
- [ ] Send a direct three-decimal request and assert validation failure plus zero records for the unique apply number.
- [ ] Formally delete any created cost/project records, log out, disable the test tenants, and verify final status. Report HTTP status, CommonResult code/msg, exact decimal text, record counts, and cleanup counts without credentials.
