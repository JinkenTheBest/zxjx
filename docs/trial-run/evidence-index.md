# Trial evidence index

Status: `complete_non_load_evidence_load_cancelled`

This index is completed once per approved trial run. Do not replace missing evidence with Compose health checks, static script validation, or estimates.

## Run identity

| Field | Value |
|---|---|
| `TRIAL_RUN_ID` | `trial-20260803o13e` |
| environment approval reference | MC-19/20/21/24 user approval; isolated local stack |
| API base URL fingerprint | `http://127.0.0.1:49080/admin-api` |
| application commit | baseline `48d4dd7b` plus this O13 closeout change set |
| schema/seed commit | baseline `48d4dd7b`; isolated report rows repaired manually and recorded as a blocker |
| start/end time and timezone | 2026-08-03 to 2026-08-04, Asia/Shanghai; cleanup verified 2026-08-04 04:02 |
| k6 version/image digest | not applicable; execution cancelled before k6 start |
| scenario and command | real provisioning through `projectCompletion`; load commands not run |
| load profile / duration / primary VUs / canary VUs | all profiles cancelled / not evaluated |
| participant accounts / peak VUs | 100 participants + 8 controls provisioned / peak VUs not run |
| external run state | `%TEMP%\zxjx-o13-state\trial-20260803o13e` |
| external environment evidence | `%TEMP%\zxjx-o13-evidence\trial-20260803o13e` |

The API URL entry records scheme, host, port and base path but no credentials or query secrets. Account and fixture manifests are referenced by checksum only and remain untracked.

## Required artifacts

| Artifact | Required content | Location | Status |
|---|---|---|---|
| k6 console log | command, scenario progress, threshold result | not created | cancelled / not evaluated |
| k6 summary JSON | request count, checks, failures, p50/p95/p99 | not created | cancelled / not evaluated |
| scenario configuration | VUs, duration, thresholds, think time, destructive flags | repository scripts | prepared; execution cancelled |
| account manifest checksum | SHA-256 and count by role, never credentials | external state publication `ec51e99b36d73a415835` | passed; overall digest `ec51e99b36d73a415835f060ac8f3cda1c32e5ac806699f7c90fc671126f78fc` |
| fixture manifest checksum | SHA-256, exact environment/manifest run ID match, owner user IDs, touched scope, Long/Boolean response types and authoritative GET result contract; never secrets | external state publication `ec51e99b36d73a415835` | passed |
| provisioning checkpoint/manifest | matching revision, state digest, 3,791 verified resources | external run state | passed; revision `17674`, digest `112f897ec67e78d6846d65cfb1157c458245e89442cdc671e727ad7b22f46e09` |
| account login preflight | attempted/succeeded/failed for all 100 participants and 8 controls | not created | cancelled / not evaluated |
| canary lifecycle | same GET/no-body path/query for all three stages; participant target owner proves baseline and restore with matching entity/project plus response `ownerUserId` or attachment `uploadUserId`; distinct-control-tenant account performs only the two cross-tenant denies, and a different same-tenant non-owner participant performs each other deny; deny HTTP 200/403/404 with exact `code/msg/data`, null data, and endpoint-specific code only 403/404/1050100200/1050100000; exact target result for all seven types | not created | cancelled / not evaluated |
| attachment content boundary | content byte count and authorization | anonymous runtime probe | failed: HTTP 200, 69 bytes, `application/pdf` |
| MC-11 knowledge read API | exact `POST /project/ai/knowledge/retrieve` under `project:ai:query`; successful `CommonResult.data` non-empty evidence list; every `projectId` belongs to the requested `projectIds`; valid `id`, `content`, and `similarity` | external provisioning resource set | passed for provisioning; load read not evaluated |
| destructive ownership preflight | dedicated owner username/user ID/tenant and isolated touched scope | external fixture publication | prepared and verified; k6 execution cancelled |
| bounded destructive stage | `destructive_once` owner plans | not executed | cancelled / not evaluated |
| destructive concurrency control | server-side state lock, idempotency and conditional-update evidence for every destructive endpoint | not executed | cancelled / not evaluated |
| server resource metrics | CPU, memory, JVM, connection pools and GC over run window | not created | cancelled / not evaluated |
| database metrics | CPU, active connections, slow queries, locks and deadlocks | not created | cancelled / not evaluated |
| error samples | sanitized functional findings and bounded Compose logs | external evidence + reports | passed for non-load evidence |
| consistency results | verified provisioning entities and same-project completion facts | external checkpoint/manifest | passed for provisioning only; load mutation checks not evaluated |
| before/after dataset counts | requested/succeeded/failed/skipped by destructive action | not created | cancelled / not evaluated |
| isolated-stack cleanup | `COMPLETE`, exact project down, post-cleanup absence proof | external evidence directory | passed; containers=0, volumes=0, networks=0 |

## Metric summary

| Metric | Main flow | Read-heavy | Approved threshold |
|---|---:|---:|---:|
| peak VUs | cancelled | cancelled | not evaluated |
| requests | not run | not run | record only |
| successful business responses | not run | not run | record only |
| failed business responses | not run | not run | main `<0.01`; read-heavy `<0.005` |
| skipped actions | not run | not run | zero unexplained skips |
| critical failures by gate | not run | not run | exactly zero for every declared gate |
| critical failure rate by gate | not run | not run | exactly zero for every declared gate |
| missing declared gates | not run | not run | zero; every gate metric and threshold exists with samples |
| HTTP failure rate | not run | not run | main `<0.01`; read-heavy `<0.005` |
| check rate | not run | not run | main `>0.99`; read-heavy `>0.995` |
| p50 | not run | not run | record only |
| p95 | not run | not run | main `<1500ms`; read-heavy `<1000ms` |
| p99 | not run | not run | main `<3000ms`; read-heavy `<2000ms` |

## Consistency gates

- [ ] Every confirmed inbound/outbound/approval action has exactly one source record.
- [ ] Every reversal query over `/project/stock-ledger/page` has exactly one source and one `reverseFlag=true` row whose `reverseSourceId` equals the source ID.
- [ ] Stock arithmetic holds for every row returned by the current run's touched `projectId/bizType/bizId` queries.
- [ ] Each touched acceptance record matches its project and satisfies `qualifiedQty + unqualifiedQty = batchQty`.
- [ ] Duplicate callback/retry samples did not create duplicate business or ledger records.
- [ ] All seven canaries used the participant target owner for baseline and restore, with response `ownerUserId` or attachment `uploadUserId` matching that verifier; only the two cross-tenant denies used distinct-control-tenant accounts, the other five used different same-tenant non-owner participants, deny disclosed no protected fields, and all three stages used the same GET/no-body target.
- [ ] Attachment content authorization passed. It did not: an anonymous request returned HTTP 200 and the PDF bytes.
- [ ] No destructive action touched a record outside the approved tenant and `TRIAL_RUN_ID`.
- [x] The automated cleanup collected evidence, then destroyed `zxjx-o13-trial-20260803o13e`; post-cleanup counts were zero containers, volumes, and networks.

## Decision

Decision: `NO_GO_SECURITY_AND_SEED_GAPS`. Load remains `cancelled/not_evaluated` and is not counted as passed. See `performance-error-report.md` and `acceptance-report.md`.
