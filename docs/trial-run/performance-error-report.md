# Trial performance and error report

Status: `cancelled_by_user_not_run`

## Scope

The user cancelled pressure/load testing on 2026-08-04 before any k6 profile started. All four profiles are `cancelled/not_evaluated`: they are neither passed nor failed and provide no capacity conclusion. A future capacity decision requires a new run ID and a complete execution.

The approved isolated environment and non-load provisioning did run. Run `trial-20260803o13e` published 3,791 verified resources and external fixture artifacts; these are functional setup facts only, not concurrency, latency, throughput, or stability evidence.

The configured assembly keeps duration `main_flow` read-only and places all writes in bounded `destructive_once` owner plans using `per-vu-iterations`, with each owner/fixture executed once. For every canary, the participant target owner performs the authorized baseline and teardown restore; distinct-tenant control accounts perform only the two cross-tenant denies, while different same-tenant non-owner participants perform the other five denies. Permission deny evidence may use HTTP 200/403/404 only when the response is exactly `code/msg/data`, has null data, and uses the interface-specific code 403/404/1050100200/1050100000; no runtime evidence has been collected.

MC-11 provisioning exercised exact `POST /project/ai/knowledge/retrieve` under `project:ai:query` and required a successful non-empty evidence list whose `projectId` belongs to the requested project IDs and whose `id`, `content`, and `similarity` have valid core types. Destructive fixtures retain real Long/Boolean responses followed by an authoritative GET; `destructive_once` remained prepared but was not executed after cancellation.

## Results

| Profile | Scenario | Primary VUs | Duration | Canary VUs | Requests | Success | Failure | p50 | p95 | p99 | Threshold result |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---|
| `normal-10` | main flow / read-heavy | 10 | 10m | 7 one-shot | not run | not run | not run | not run | not run | not run | not evaluated |
| `peak-20` | main flow / read-heavy | 20 | 2m | 7 one-shot | not run | not run | not run | not run | not run | not run | not evaluated |
| `peak-50` | main flow / read-heavy | 50 | 5m | 7 one-shot | not run | not run | not run | not run | not run | not run | not evaluated |
| `peak-100` | main flow / read-heavy | 100 | 10m | 7 one-shot | not run | not run | not run | not run | not run | not run | not evaluated |

The seven canaries run in a sequential bounded window; they are part of every run but do not raise simultaneous concurrency above the primary VU count. Normal and peak profiles share the same threshold policy. Main-flow gates are check rate `>0.99`, HTTP and business failure rates `<0.01`, p95 `<1500ms`, and p99 `<3000ms`. Read-heavy gates are check rate `>0.995`, HTTP and business failure rates `<0.005`, p95 `<1000ms`, and p99 `<2000ms`. Runtime overrides may only tighten these values.

## Resource observations

No time-series server, JVM, database, object-storage, or host metrics were collected because load execution was cancelled. Compose health and bounded logs are environment evidence only.

## Error samples

Confirmed non-load findings are: anonymous GET of a real attachment URL returned HTTP 200 with 69 PDF bytes; new-tenant report metadata was absent until an isolated-database repair; and artifact publication initially rejected valid Spring `LocalDate` arrays and decimal-scale variants before typed comparison was added. Evidence remains sanitized and contains no raw credentials or attachment body.

## Confirmed gaps

- Attachment content is publicly retrievable through the infrastructure file URL; project attachment metadata permission does not protect the bytes.
- Tenant creation does not initialize the report object/view/column configuration. The run completed only after an isolated DB repair, so clean provisioning remains unproved.
- Full participant/control login preflight, permission canaries, browser flows, load consistency actions, and all performance gates were cancelled and remain not evaluated.
- Same-directory `SHA256SUMS` detects accidental changes but is not an external authenticity signature and must not be described as tamper-proof evidence.

## Cleanup result

| Run ID | Cleanup owner | Evidence collected before cleanup | Exact Compose project | Volumes destroyed | Result |
|---|---|---|---|---|---|
| `trial-20260803o13e` | automated runner | `COMPLETE` present | `zxjx-o13-trial-20260803o13e` | destroyed | passed; 0 containers/volumes/networks |

Cleanup is successful only after `Invoke-O13Environment.ps1 -Action Down` records the evidence `COMPLETE` marker and removes the exact `zxjx-o13-<run-id>` stack with `--volumes --remove-orphans`.

## Repair budget

No load repair/rerun round occurred. Provisioning and tooling repairs do not convert the cancelled load profiles into an evaluated run.
