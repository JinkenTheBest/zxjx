# Reproducible 100-user trial

These k6 scenarios exercise the approved project APIs with one account per virtual user. They do not provision accounts or fixtures, and they refuse to start unless the runtime target exactly matches the approved isolated environment.

## Required inputs

- `TRIAL_BASE_URL`: full API base ending in `/admin-api`.
- `TRIAL_APPROVED_BASE_URL`: exact API base recorded in the environment approval; it must equal `TRIAL_BASE_URL`.
- `TRIAL_ENVIRONMENT=isolated`.
- `TRIAL_APPROVAL_ID`: URL-bound approval reference in the form `APR-YYYYMMDD-<8-HEX>`.
- `TRIAL_ACCOUNTS_FILE`: untracked JSON array containing at least 100 participant accounts.
- `TRIAL_CONTROL_ACCOUNTS_FILE`: untracked JSON array containing one account per role in a distinct control tenant.
- `TRIAL_FIXTURES_FILE`: untracked JSON fixture manifest.
- `TRIAL_RUN_ID`: run-scoped identifier that must exactly match the manifest `runId`.
- `TRIAL_LOAD_PROFILE`: one of `normal-10`, `peak-20`, `peak-50`, or `peak-100`; omitted means `normal-10`.
- `TRIAL_TARGET_VUS` and `TRIAL_DURATION`: optional compatibility assertions. When supplied, they must exactly match the selected profile and cannot create an ad hoc load level.

The final eight hexadecimal characters are the FNV-1a hash of the normalized approved base URL. Generate the value with `buildApprovalId` from `lib/trial-contract.js`; changing the target invalidates the approval. The target must match the approved URL exactly and use a loopback hostname (`localhost`, `127.0.0.0/8`, or `::1`); externally resolvable hosts are rejected even when their approval hash is known. Credentials, tokens, tenant IDs and fixture files must remain outside Git.

## Approved load profiles

| Profile | Primary VUs | Primary duration | Permission canaries | Purpose |
|---|---:|---:|---:|---|
| `normal-10` | 10 | 10m | 7 one-shot VUs | normal operating level |
| `peak-20` | 20 | 2m | 7 one-shot VUs | first peak gate |
| `peak-50` | 50 | 5m | 7 one-shot VUs | second peak gate |
| `peak-100` | 100 | 10m | 7 one-shot VUs | extreme peak gate |

The peak gate is the complete `peak-20` -> `peak-50` -> `peak-100` ladder. Passing `normal-10` never substitutes for a peak stage. The seven canaries run in their existing bounded one-shot window after primary traffic, so `peak-100` means 100 concurrent primary VUs plus all seven permission boundaries in the same trial run, not 107 simultaneous VUs. Every profile uses the same threshold policy; optional threshold environment values may tighten a gate but cannot relax it.

## Account manifest

Each array element has `username`, `password`, `roleCode`, numeric `userId`, and numeric `tenantId`. Usernames must satisfy the platform's 4-30 character letters-and-digits rule. Usernames and user IDs are unique, and login succeeds only when the response `userId` equals the declared account. The participant manifest must contain all eight roles and the minimum distribution in `docs/trial-run/role-matrix.md`; extra accounts are allowed. For fewer than 100 VUs, the script uses deterministic largest-remainder allocation against the fixed `4/8/12/12/12/32/10/10` matrix, while retaining at least one account per role. The control manifest contains exactly eight accounts in a different tenant. Setup attempts login for every participant and all eight controls, regardless of `TRIAL_TARGET_VUS`, and aborts after reporting any failed account count.

## Fixture manifest

The object has numeric `tenantId`, the current `runId`, non-empty `touchedProjectIds` and `touchedActionIds`, a `datasetCounts` snapshot, and non-empty arrays named `projects`, `processTasks`, `workReportDrafts`, `handovers`, `acceptanceDrafts`, `inboundDraftIds`, `outboundDraftIds`, `approvalTasks`, `reportDefinitions`, `attachments`, `aiTasks`, `knowledgeQueries`, `permissionCanaries`, `datasetCountChecks`, `reversalActions`, `consistencyRequiredActions`, and `consistencyChecks`. Manifest `runId` must equal `TRIAL_RUN_ID`. Every destructive fixture uses that run ID, declares a `projectId` and `actionId` contained in the top-level touched arrays, and every stock, acceptance, duplicate, and reversal query is a subset of the same scope. Coverage is derived from the actual fixtures: every reversal action requires exactly one stock and reversal query, every acceptance action exactly one capacity query, and every inbound action exactly one duplicate query. `consistencyRequiredActions` may add supported checks but cannot remove or replace these derived requirements.

Each active read fixture is bound to one selected account by username, user ID and tenant. A successful read must return non-empty fixed entity/project evidence; endpoints without owner or tenant response fields use an explicit authenticated-account/owned-fixture contract instead of inventing response fields. An attachment fixture additionally requires `recordId` or `fileName`, `minimumBytes >= 1`, and an `allowedHosts` array; the scenario resolves `/project/attachment/list` and then reads the returned `fileUrl` with redirects disabled. Only a same-origin relative URL receives `Authorization` and `tenant-id`. Absolute and network-path URLs receive no business headers; a cross-origin URL is accepted only when its exact host is explicitly allowlisted. Unsupported schemes, URL credentials, dot segments, encoded separators/control characters, double encoding, backslashes, and unlisted cross-origin hosts are rejected. Association metadata alone is not a successful attachment read.

A write or reversal fixture must include `ownerUsername`, `ownerUserId`, `runId`, `tenantId`, `projectId`, `actionId`, `projectPool=isolated-destructive`, and either a complete `payload` or the identifier required by that action. The current login account must match all three declared owner identity values: username, user ID, and tenant. `serverRead` is always GET with no body. Work report, handover, acceptance, and inbound pre-reads use `/project/mobile/work-report/get`, `/project/mobile/process-handover/get`, `/project/mobile/acceptance-record/get`, and `/project/mobile/product-inbound/get`; outbound and approval use their authoritative management GET endpoints.

`serverRead.scopeProof` is explicit. `metadata` applies only when the real response exposes fixture `customData`; its field map must prove `runId`, tenant, project pool, and owner username in addition to actual entity/project/owner fields. Handover and approval use `owner_scoped`: their real VOs do not expose those fixture metadata fields, so the proof instead combines a dedicated account, isolated trial project pool, fixed entity/task/process IDs, current-account GET authorization, and the actual `id/projectId/reviewerUserId`, `approvalDetail.todoTask.id`, and `application.projectId/processInstanceId` fields. The manifest never invents `runId`, `tenantId`, `projectPool`, `ownerUsername`, or `actionId` response fields.

Every fixture declares `responseType` as `id` or `boolean`. Work-report and acceptance creates must return a positive Long ID; handover approval, inbound/outbound confirm, approval decision, and reversal must return Boolean `true`. `resultRead` then performs an authoritative GET: create IDs become the GET `id`, while Boolean actions reuse the fixed entity/task identifiers. The result map verifies the real entity, project, process/owner fields where exposed, plus the expected post-write status. The touched `projectId` and local `actionId` remain manifest scope, not fabricated response properties. Request selectors must still match the pre-read entity before dispatch, and the authoritative GET plus consistency queries must pass after dispatch.

This client-side read-before-write gate narrows accidental targeting but does not make the operation atomic or eliminate server TOCTOU races. A real-environment acceptance therefore still requires evidence of a server-side state lock, idempotency enforcement, and conditional update semantics for each destructive endpoint.

Each of the seven permission canary types appears exactly once and has a unique deny account, so the one-shot canary VUs never share an account. Every canary declares `method=GET`, no body, `verifierUsername`, `ownerUsername`, `targetTenantId`, `targetId`, `targetProjectId`, `targetOwnerUsername`, `targetOwnerUserId`, `targetIdPath`, `targetProjectIdPath`, and `targetOwnerUserIdPath`. The participant `verifierUsername` is the target's real owner: the participant verifier GET response for the authorized baseline must expose the target entity `id` and an independent `projectId`, and response `ownerUserId` (or attachment `uploadUserId`) must equal both `targetOwnerUserId` and the verifier's login `userId`. An optional tenant field path must also be independent; when tenant identity is not exposed, the participant verifier's tenant plus a successful baseline/restore read supplies the existence proof. The manifest values cannot self-certify any of these target facts.

Only the `cross_tenant` and `cross_tenant_attachment` deny probes use `ownerUsername` from the distinct control tenant. The other five deny probes use a same-tenant participant whose username differs from the participant verifier and who does not own the target. Baseline, deny, and teardown restore all use the same generated GET/no-body path and query; baseline and restore use the original participant verifier, while only the middle deny uses `ownerUsername`. Setup passes teardown only the required participant-verifier token and sanitized username/role/tenant identity, never passwords or loggable token data.

Canary probes use `/project/process-task/get` or `/project/attachment/list`. Transport status may be HTTP `200`, `403`, or `404`, but the JSON body must contain exactly `code`, `msg`, and `data`; `data` must be null. Global `FORBIDDEN=403` and `NOT_FOUND=404` are accepted by both interfaces; `PROCESS_TASK_NOT_EXISTS=1050100200` is accepted only for the process endpoint and `ATTACHMENT_NOT_EXISTS=1050100000` only for the attachment endpoint. Arbitrary or cross-interface codes, string codes, missing or extra fields, entity data, and non-JSON bodies fail closed. Every canary type must restore successfully and still match its exact target; restore 404 or 500 remains a gate failure.

MC-11 uses the approved read-only contract `POST /project/ai/knowledge/retrieve` with permission `project:ai:query`. Despite using POST to carry a JSON body, retrieval is read-only: it runs once per authorized owner in the bounded `knowledge_once` scenario, is never included in continuous or destructive traffic, and does not require `TRIAL_ALLOW_DESTRUCTIVE`. The response must be a successful `CommonResult` whose `data` is a non-empty evidence list no larger than the requested `limit`. Every evidence `projectId` must belong to the requested project IDs, and every item must contain a positive integer `id`, non-empty string `content`, and finite numeric `similarity` in `[-1, 1]`. An empty or oversized list, out-of-scope project, malformed item, or different envelope fails the scenario gate. The contract is configured, but the real trial and its response evidence remain `not_run`.

Each `knowledgeQueries` fixture has this exact owner-bound shape:

```json
{
  "ownerUsername": "o13lead001",
  "ownerUserId": 10000,
  "tenantId": 10,
  "expectation": "allowed",
  "query": "quality",
  "allowedProjectIds": [7001],
  "forbiddenProjectIds": [99001],
  "limit": 5
}
```

`query` is non-empty, allowed and forbidden project arrays are disjoint positive integer lists, and `limit` is required in the server-supported range 1-50. The manifest must contain both allowed and forbidden evidence fixtures. A rebuild call is not accepted as knowledge-read evidence.

## Destructive gate

The mixed main flow refuses to start unless both values are present:

```text
TRIAL_ALLOW_DESTRUCTIVE=true
TRIAL_RUN_ID=trial-<8-to-32-lowercase-alphanumeric-characters>
```

Only records owned by the current account, tagged with the same run ID, and marked as members of the `isolated-destructive` project pool can be mutated. Permission canaries use seven unique deny accounts: distinct-control-tenant accounts for the two cross-tenant probes and same-tenant non-owner participants for the other five. Every canary deny must return a fail-closed response with no data; the participant target owner must prove baseline and restore. Dataset count checks run before load; reversal actions and consistency checks are first-class k6 phases and abort the run when their assertions fail.

The duration-based `main_flow` scenario is read-only. All six write actions run in the separate `destructive_once` scenario with the k6 `per-vu-iterations` executor, one iteration per owner plan. A plan logs in once for that owner and executes each owned fixture once in deterministic action/manifest order; duplicate entity fixtures are rejected before load. This bounds write concurrency by the number of destructive owners and prevents `__ITER` from reusing one-shot approval, handover, acceptance, confirm, or work-report fixtures. Write responses, authoritative result GETs, consistency checks, and the `destructive_once` zero-tolerance gate must all pass before teardown reversals run.

Continuous, knowledge, destructive and canary windows are sequential. The scheduler includes each one-shot scenario's explicit 30-second `gracefulStop` before starting the next window, hard-limits the peak to 100 VUs, requires zero dropped iterations, and assigns accounts with k6's globally unique `execution.vu.idInTest` or the one-shot scenario iteration index.

## Isolated environment lifecycle

The approved API remains `http://127.0.0.1:49080/admin-api`. MySQL, Redis and pgvector ports are not published, and all data volumes belong to the exact `zxjx-o13-<run-id>` Compose project. Print the non-secret runtime parameters before startup:

```powershell
./script/trial-run/environment/Invoke-O13Environment.ps1 -Action Parameters -RunId trial-20260730a1b2 -LoadProfile normal-10
```

Use the same `RunId`, `LoadProfile`, and Qwen switch for `Validate`, `Up`, `Collect`, and `Down`. `Down` is the cleanup operation: it first collects evidence, requires the `COMPLETE` marker, then destroys the exact isolated project with `down --volumes --remove-orphans`. The cleanup owner must record this evidence; recovery means rebuilding and reprovisioning the disposable stack, not restoring its destroyed volumes.

`Validate` and `Up` first run `script/docker/tests/verify-application-config-security.Tests.ps1`, then the O13 sensitive-literal scanner, before Docker image or Compose validation. The scanner intentionally covers the real `yudao-server/src/main/resources/application.yaml` and configuration files under `script/trial-run/environment`; it excludes `.git`, `.worktrees`, build output, dependency directories, tests and fixtures. Java and general-purpose scripts are outside this scanner's bounded responsibility and require their own review or security tooling.

The five consistency checks are fixed contracts, not arbitrary expressions:

| Type | Endpoint | Invariant |
|---|---|---|
| `stock_balance` | `/project/stock-ledger/page` by touched `projectId/bizType/bizId` | every scoped row satisfies `beforeQty + changeQty = afterQty` |
| `reversal_link` | `/project/stock-ledger/page` by the same touched `projectId/bizType/bizId` | exactly one source and one reverse row; `reverseSourceId` equals the source ID and paired quantities sum to zero |
| `acceptance_capacity` | `/project/acceptance-record/get` by touched record ID | the returned project/record matches the query and non-negative quantities satisfy `qualifiedQty + unqualifiedQty = batchQty` |
| `duplicate_count` | `/project/product-inbound/page` by touched project and run-unique `inboundNo` | exactly one row is returned and its ID/project/business number match the touched action |
| `tenant_isolation` | preflight `cross_tenant` canary endpoint and participant-owned target | the distinct-control-tenant deny account cannot read the same proved target and receives no data |

Every critical operation records `trial_critical_failures` and `trial_critical_failure_rate` with a `gate` label, including a zero-valued counter sample on success. Each script has zero-tolerance thresholds for preflight, its load scenario, permission canaries, and teardown. `handleSummary` rejects non-zero failures, failed thresholds, or any declared gate whose counter/rate metric, threshold, or execution samples are missing; missing gates are counted separately and never treated as zero. Sanitized console samples contain only gate/action/role, HTTP status, business code, and request ID.

## Commands

Run contract tests before invoking k6:

```powershell
node --test script/trial-run/tests/*.test.js
```

Run the mixed main flow:

```powershell
k6 run script/trial-run/k6-main-flow.js
```

Run the read-heavy flow:

```powershell
k6 run script/trial-run/k6-read-heavy.js
```

Set `TRIAL_LOAD_PROFILE=normal-10` for the normal operating check. Peak acceptance must run `peak-20`, `peak-50`, and `peak-100` in order without changing the fixed service gates. Do not run the next stage after a failed threshold or consistency gate.

Set k6 output explicitly in the approved environment, for example `--summary-export <run-dir>/summary.json`. Preserve the console log, summary, environment metadata, account/canary/destructive preflight results, server resource metrics and post-run consistency results under the evidence index. Do not claim a trial pass from script syntax checks, `k6 inspect`, or Compose health alone.
