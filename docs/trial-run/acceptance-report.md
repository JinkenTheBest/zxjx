# 100-user trial acceptance report

Status: `completed_no_go`

Approved isolated run `trial-20260803o13e` completed real API provisioning for 100 participant accounts, eight control accounts, and 3,791 verified resources. Matching external state and fixture publications were produced, evidence was collected, and the exact disposable Compose project was destroyed with no residual container, volume, or network.

The user cancelled all pressure/load execution. No k6 profile, browser trial, latency measurement, throughput measurement, or capacity gate was run or passed.

## Scenario decision

| Scenario | Result | Evidence |
|---|---|---|
| 100 participant + 8 control account provisioning | passed | external checkpoint/manifest revision `17674` |
| full account login preflight and permission canaries | not evaluated | k6 execution cancelled; provisioning logins are not a complete preflight substitute |
| project/contract/process production facts | passed with repair | real API provisioning completed; report metadata required isolated DB repair |
| work report and handover chain | passed for provisioning | deterministic request IDs and verified lifecycle evidence |
| batch acceptance, inbound/outbound, stock and delivery | passed for provisioning | server IDs and same-project completion facts persisted |
| cost workflow and derived ledgers | passed for provisioning | workflow assignees and typed amount/date evidence verified |
| report query in a clean new tenant | failed | tenant creation did not initialize report definitions |
| attachment association metadata | passed for participant positive path | cross-tenant denial canary was cancelled and is not evaluated |
| attachment content authorization | failed | anonymous GET returned HTTP 200 and 69 PDF bytes |
| AI task and MC-11 knowledge provisioning | passed for provisioning | completed stages persisted in the verified resource set |
| normal/peak load and browser scenarios | cancelled | no request, latency, resource, or threshold result exists |

## Operational prerequisites

- Protected attachment content endpoint that rejects unauthenticated and cross-tenant callers.
- Deterministic tenant bootstrap or migration that initializes report definitions without manual DB repair.
- A new approved run ID if load or browser acceptance is re-authorized; cancelled profiles cannot be resumed as passed.
- At least 100 validated participant accounts plus exactly eight negative-control accounts.
- Successful login evidence for all 100 participants and all eight controls, independent of peak VUs.
- Authorized baseline and restore proof from the participant target owner for every permission canary, with the response entity/project and `ownerUserId` or attachment `uploadUserId` matching that verifier's login identity. The two cross-tenant denies are executed only by distinct-control-tenant accounts; the other five denies are executed by different same-tenant non-owner participants. All three stages use the exact same GET/no-body path and query. Deny accepts only HTTP 200/403/404 with exactly `code/msg/data`, null data, and the endpoint-specific code 403/404/1050100200/1050100000.
- Exact environment/manifest run ID match; every destructive fixture is bound to declared touched project/action IDs and a dedicated owner username/user ID/tenant.
- Owner-authenticated server reads using real VO fields: metadata proof where `customData` exists, and owner-scoped current-account GET plus fixed entity/task/process IDs for handover and approval.
- Real Long/Boolean write responses followed by an authoritative GET that proves entity, project and expected post-write status; no fabricated project/action fields in the write response.
- Duration `main_flow` remains read-only; `destructive_once` uses `per-vu-iterations`, one iteration per owner plan and each owned fixture once while covering all six write actions.
- Server-side state-lock, idempotency and conditional-update evidence for destructive endpoints; the client pre-read does not eliminate TOCTOU races.
- k6 output, application/JVM/database metrics and sanitized logs.
- Named rollback owner, database backup/recovery point and destructive dataset reset procedure.
- Named cleanup owner and evidence that the exact `zxjx-o13-<run-id>` Compose project and its disposable volumes were destroyed after evidence collection. Recovery is clean rebuild and reprovisioning.
- MC-11 callers with `project:ai:query`, request-body capture proving non-empty `query` and numeric `projectIds` plus optional positive `limit`, and a successful `CommonResult.data` non-empty evidence list from the exact POST `/project/ai/knowledge/retrieve` endpoint. Every evidence `projectId` must be in the requested `projectIds`; `id`, `content`, and `similarity` must have valid core types.

## Unresolved risks

- No load or multi-role browser trial was run; pressure profiles are cancelled/not evaluated, not failed or passed.
- The infrastructure file URL is anonymously readable. Metadata tenant isolation cannot be extrapolated to attachment content authorization.
- New tenants lack report object/view/column initialization. The isolated DB repair is evidence of the gap, not a supported fix.
- Same-directory checksums provide integrity checking against accidental change, not an external authenticity anchor.

## Go / no-go

Decision: `NO_GO_SECURITY_AND_SEED_GAPS`.

The pressure-test cancellation is recorded separately as `cancelled/not_evaluated`; it is not converted into a fabricated failure or pass. The blocking product findings are anonymously downloadable attachment content and missing automatic report configuration for new tenants.

## Load ladder decision

| Profile | Primary VUs | Duration | Seven canaries | Thresholds | Result |
|---|---:|---:|---|---|---|
| `normal-10` | 10 | 10m | not run | not evaluated | cancelled by user |
| `peak-20` | 20 | 2m | not run | not evaluated | cancelled by user |
| `peak-50` | 50 | 5m | not run | not evaluated | cancelled by user |
| `peak-100` | 100 | 10m | not run | not evaluated | cancelled by user |

No profile produced a capacity decision. Any future performance acceptance must use a new run ID and complete the newly approved scope.
