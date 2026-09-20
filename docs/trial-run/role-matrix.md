# 100-user trial role and data matrix

## Scope

The trial uses 100 participant accounts in one isolated trial tenant. Approved concurrency is configured per run and may be lower than 100; a 100-VU run requires explicit environment approval. Eight additional accounts in a second tenant are negative controls and are not part of the participant load. Trial accounts and data must never be created by the general-purpose `db/seed.sql`.

Credentials are supplied at runtime through an untracked account manifest or environment variables. Passwords, access tokens, tenant IDs, and production identifiers must not be committed.

## Account matrix

| Role code | Participants | Control accounts | Primary workload | Data scope |
|---|---:|---:|---|---|
| `project_leader` | 4 | 1 | dashboards, reports, trace queries | all project data |
| `project_prod_admin` | 8 | 1 | project, process, approval, acceptance administration | all project data |
| `project_dispatcher` | 12 | 1 | task assignment, handover, inbound/outbound | all project data |
| `project_workshop_manager` | 12 | 1 | department-tree task review and handover approval | department and descendants |
| `project_workshop_stat` | 12 | 1 | department reports, acceptance and inventory reads | own department |
| `project_worker` | 32 | 1 | assigned task reads, work-report submission | assigned project/task and self-created records |
| `project_purchase` | 10 | 1 | requisition and plan-approval task reads | approval objects only; no general project list |
| `project_finance` | 10 | 1 | cost application, ledger and approval task reads | approval/cost objects only; no general project list |
| **Total** | **100** | **8** |  |  |

Participant usernames use the platform-compatible form `trial<roleAlias><nnn>` with letters and digits only, for example `trialworker001` and `trialprodadmin001`. Control usernames use `ctrl<roleAlias>001`. Account provisioning must fail when an expected role, department, or tenant cannot be resolved exactly.

## Tenant and department layout

| Tenant | Purpose | Departments |
|---|---|---|
| `trial-primary` | all load traffic and destructive isolated scenarios | HQ, Production, Workshop-A, Workshop-B, Purchase, Finance |
| `trial-control` | distinct-tenant environment proof and deny execution for `cross_tenant` and `cross_tenant_attachment` only | Control-HQ, Control-Workshop, Control-Purchase, Control-Finance |

`Workshop-A` and `Workshop-B` are children of `Production`. Workshop managers are split evenly across both workshop roots; workshop statistics and workers belong to one workshop only. Leader, production administrator, and dispatcher accounts belong to HQ or Production. Purchase and finance accounts belong to their matching departments.

Every participant has exactly one project role. Test fixtures may add framework-level login roles only when required by the platform, but must not add a second project role that would widen data scope.

## Project visibility matrix

The primary tenant contains four project pools with non-overlapping identifiers:

| Pool | Projects | Assignment |
|---|---:|---|
| `shared-active` | 12 | visible to global roles; six owned by each workshop branch |
| `shared-completed` | 4 | read-heavy report, contract, trace and ledger queries |
| `isolated-destructive` | 4 | create/confirm/reverse scenarios only; reset between runs |
| `permission-canary` | 4 | one project per visibility boundary; never mutated by load scripts |

Runtime project codes use the fixed prefixes `TRIAL-SA-`, `TRIAL-SC-`, `TRIAL-ID-`, and `TRIAL-PC-` for the four pools above. Preflight count queries filter by these prefixes so a healthy total project count cannot hide a missing pool.

Managers may see their workshop branch, statistics users only their own department, and workers only explicitly assigned projects/tasks and self-created reports. Worker read-heavy traffic uses only the current-user mobile routes `/project/mobile/process-task/page`, `/project/mobile/process-task/get`, and `/project/mobile/work-report/page`; work-report destructive pre-read and result verification use `/project/mobile/work-report/get`. Purchase and finance users call only their authorized approval and ledger endpoints. For every permission canary, a `trial-primary` participant verifier is the target's real owner and proves the authorized baseline: the response entity/project must match the declared target and its `ownerUserId`, or attachment `uploadUserId`, must match the verifier's login `userId`. Only the `cross_tenant` and `cross_tenant_attachment` deny probes are executed by distinct-tenant `trial-control` accounts. The other five deny probes are executed by same-tenant `trial-primary` participants who differ from the verifier and do not own the target. Each deny must fail closed without revealing record contents. The original participant verifier repeats the identical GET/no-body path and query after the deny probe; all seven restores must prove that the exact entity/project target still exists and remains owned by that verifier.

## Minimum data volume

| Domain | Minimum primary-tenant volume | Required distribution |
|---|---:|---|
| projects/orders | 24 | 12 active, 4 completed, 4 destructive, 4 permission canaries |
| contracts | 24 | one contract per project, with attachment references on at least 8 |
| process tasks | 240 | at least 10 per active project; assigned across both workshops |
| work reports | 1,200 | at least 20 per workshop and 5 per worker participant |
| handover reviews | 120 | pending, approved, and rejected fixtures |
| plan approvals | 80 | purchase, finance/expense, and responsible branches; outsourcing fixtures remain excluded until O12 is approved |
| material requisitions | 100 | draft, processing, confirmed, rejected, and reversed fixtures |
| cost applications | 80 | 40 confirmed through the real approval workflow and 40 draft fixtures; rejected and superseded states are exercised only by isolated operation scenarios |
| acceptance batches | 120 | qualified, rework, recheck, and partial-inbound chains |
| materials | 80 | positive, zero, low-stock, and insufficient-stock cases |
| stock ledger rows | 800 | inbound, outbound, requisition, and reversal directions |
| product inbound/outbound | 160 | draft, confirmed, partial, signed-off, and reversed fixtures |
| report definitions | 8 | project, progress, work-hour, cost, receipt, inventory, quality, contract |
| AI/knowledge records | 80 | read-only completed or failed tasks with no live model dependency |

Fixture creation is deterministic and idempotent. A dataset is identified by `TRIAL_RUN_ID`; repeated provisioning with the same ID must return the existing fixture identifiers or fail with an explicit conflict, never create silent duplicates.

## Runtime allocation

The scenarios use an approved subset of the 100 participant accounts, up to one account per virtual user. Below 100 VUs, allocation is deterministic largest-remainder weighting against the fixed `4/8/12/12/12/32/10/10` role matrix, with at least one VU per role; ties follow the table order. Read-heavy traffic uses the same allocation. Each virtual user owns one account for the duration of a run; credentials and access tokens are never shared concurrently between virtual users.

Duration `main_flow` traffic is read-only. Destructive actions run only against `isolated-destructive` records in the separate `destructive_once` `per-vu-iterations` scenario and require `TRIAL_ALLOW_DESTRUCTIVE=true`. Each owner receives one bounded plan, and every owned fixture appears once; duplicate entity fixtures fail preflight instead of being retried by `__ITER`. Reversal scenarios additionally require a unique `TRIAL_RUN_ID` and must verify the source and reverse ledger records after completion.

## Entry and exit checks

Before load starts:

1. Resolve exactly two isolated tenants, eight role codes, and every named department.
2. Attempt login for all 100 enabled participant accounts and all 8 enabled control accounts, even when target VUs are lower; report every failed username count and abort on any failure.
3. For every canary, use the participant target owner as verifier for baseline and restore; confirm independent entity/project fields, `ownerUserId` or attachment `uploadUserId`, and tenant field or verifier-account proof. Use a distinct-control-tenant account only for the `cross_tenant` and `cross_tenant_attachment` deny probes; use a different same-tenant non-owner participant for the other five denies.
4. Bind each login response `userId` to the account manifest, then use the dedicated fixture owner for pre-read. Prove metadata only where the real VO exposes it; for handover and approval use owner-scoped GET authorization plus isolated pool and fixed entity IDs. After each write, validate the real Long/Boolean response and authoritative GET state.
5. Confirm minimum data volumes and all five fixed consistency endpoint/invariant contracts.
6. Abort when secrets are missing, any endpoint points at production, or the environment lacks explicit trial approval.

After load completes, report requested, successful, failed, and skipped counts by role and scenario. Verify stock, approval, acceptance, reversal, and tenant-isolation invariants before declaring the trial usable.
