# Mobile Cost Apply Exact Numeric Contract Design

**Status:** Approved by product on 2026-08-13

## Goal

Keep project identifiers and monetary amounts exact across the mobile cost-application path. The database and Java domain types remain numeric (`BIGINT`, `Long`, `DECIMAL(18,2)`, and `BigDecimal`); only the JavaScript form and JSON boundary use decimal text so the browser never rounds an identifier or amount before the server parses it.

## Scope

The first delivery covers only the H5 cost-application path:

- project ID entry, validation, normalization, and create request;
- amount entry, validation, normalization, and create request;
- cost-application response typing and list display without `Number(...)` conversion;
- mobile create-request validation for positive `Long` project IDs and positive `DECIMAL(18,2)` amounts;
- unit, request-contract, build, HTTP, and browser evidence for this path.

Material requisitions, inventory quantities, contract amounts, PC forms, and a repository-wide numeric migration are explicitly outside this first package. They must be handled as later bounded packages after this contract is accepted.

## Numeric model

### Project ID

The form stores the project ID as a string. Submission performs these steps without `Number`, `parseInt`, or JSON `BigInt`:

1. trim surrounding whitespace;
2. require ASCII digits only;
3. remove meaningless leading zeroes while preserving a single zero;
4. reject zero;
5. compare length and lexicographic order with `9223372036854775807` and reject values outside positive Java `Long` range;
6. send the canonical string in JSON.

Examples:

| Input | Result |
|---|---|
| `00020` | send `"20"` |
| `9007199254740993` | send the same exact string |
| `0`, `-1`, `20.5`, `1e3`, `9223372036854775808` | reject before request |

The backend binds the JSON string to `Long`. Responses keep the existing global contract: a safe `Long` may be a JSON number and an unsafe `Long` is a JSON string. The TypeScript boundary therefore uses `string | number`; rendering and comparison normalize with `String(value)` and never convert a high identifier to `number`.

### Amount

The form stores the amount as a string and uses a decimal keyboard hint, not `type="number"` or `v-model.number`. Submission:

1. trims surrounding whitespace;
2. accepts digits with an optional decimal point followed by one or two digits;
3. removes meaningless leading zeroes from the integer part;
4. requires a value greater than zero;
5. allows at most 16 integer digits and 2 fractional digits, matching `DECIMAL(18,2)`;
6. preserves the entered fractional digits and sends the canonical string in JSON.

Examples:

| Input | Result |
|---|---|
| `0001.20` | send `"1.20"` |
| `0.10` | send `"0.10"` |
| `9999999999999999.99` | send the same exact string |
| `0`, `-1`, `.10`, `1.`, `1.001`, `1e2`, `10000000000000000.00` | reject before request |

The server parses the JSON string into `BigDecimal`, validates positive `DECIMAL(18,2)` shape, and stores it in the existing numeric column. Responses already serialize `ProjectCostApplyRespVO.amount` with `ToStringSerializer`; H5 types it as a string and formats it using string operations only. No database column becomes text, and no arithmetic is delegated to JavaScript floating point.

## Components

### H5 request and response contract

`mobile-h5/src/api/mobileApply.ts` introduces an `ApiId = string | number` boundary. Cost create requests use `projectId: string` and `amount: string`; cost response IDs use `ApiId`, and response amount uses `string`. Cost get, submit, and version-chain functions accept `ApiId`. Material and approval contracts remain unchanged.

### H5 form

`CostApplyFormPage.vue` removes both `v-model.number` conversions. It validates and normalizes the two strings immediately before setting the existing submission lock, then passes only canonical values to `createCostApply`. Invalid values retain field-level feedback and produce no request. Existing backend-error retention, retry, and duplicate-submit behavior remain unchanged.

### H5 list

`ApplyListPage.vue` must not call `Number(item.amount).toFixed(2)`. It renders the server decimal string by padding a missing fractional part to two display digits without rounding or truncating a valid two-decimal value. An unexpected non-decimal server value is displayed as received rather than silently converted to zero.

### Backend validation

`ProjectMobileCostApplyCreateReqVO` adds positive project-ID validation plus positive amount and `@Digits(integer = 16, fraction = 2)` validation. The request-contract test must deserialize real JSON containing string values, prove the exact `Long` and `BigDecimal` received by the controller/service boundary, and prove three-decimal or oversized values are rejected before a business write.

## Error behavior

- Syntax, range, zero, negative, exponent, and excess-scale errors are field-level H5 errors and send no request.
- A valid exact request that references a missing project still reaches the real backend and displays its business `msg`; this is distinct from numeric validation.
- Direct API callers receive the existing validation error envelope for invalid precision or range. The backend must not rely on MySQL rounding.
- No fallback converts malformed input to zero, rounds it, or reports success.

## Verification

The package is accepted only when all of the following are evidenced:

1. H5 behavior tests show `9007199254740993` and `0.10` reach the mocked API as exact strings.
2. H5 negative tests cover zero, negatives, decimals/exponents in IDs, Long overflow, amount exponent notation, more than two decimal places, and more than 16 integer digits; each sends zero requests.
3. The cost list displays `9999999999999999.99` and `0.10` exactly without `Number` conversion.
4. Mobile API contract tests and the H5 production build pass.
5. Backend request-contract tests deserialize exact string values and reject invalid `DECIMAL(18,2)` input; project module compile passes.
6. After normal server/nginx deployment, a real H5 request body records the exact strings, a valid real cost record round-trips the exact amount and is formally cleaned up, and a three-decimal direct request is rejected with no record.

## Deferred decisions

- AI delivery is not part of this feature.
- The Qwen credential-table design is deferred with the rest of AI delivery.
- General Long/BigDecimal cleanup for other pages is not implied by this package.
