# O13 API Provisioning

This directory contains the resumable data supplier for the isolated O13 trial. It uses only
public HTTP APIs. It never writes workflow tables such as `ACT_*` or `FLW_*`, and it never
generates a local ID in place of an ID returned by the server.

## Dataset

The deterministic plan contains:

- 2 tenants, 8 role types, 100 participant accounts, and 8 cross-tenant control accounts.
- A department tree in each tenant.
- 24 projects with authoritative owner user and department IDs. All are created as `draft` and
  opened through the real transition API. Each of the 4 shared-completed targets references that
  same project's complete technical, 60-task, 59-handover, acceptance, inbound, outbound,
  signed-delivery, and warranty evidence bundle. The final stage performs only the real
  `warranty` to `completed` transition after verifying those facts; it never fabricates them.
- 24 contracts, 372 process tasks, 240 handovers, 80 plan approvals, and 80 pending BPM
  tasks created by starting real processes. The plan also deploys the two required BPM definitions,
  assigns the participant finance department leader, and rebuilds knowledge for the probe projects.
- 100 material requisitions, 80 cost applications (40 confirmed through the real three-node
  workflow and 40 draft), 40 derived cost-ledger fixtures, 1,200 work reports, 120 acceptance
  records, and 80 materials.
- 80 inbound records, 80 outbound records, 800 stock-ledger rows, at least 8 report
  definitions, at least 8 real attachment metadata records, 80 AI tasks, and positive and
  negative knowledge fixtures.

## API Contract

The runner requires a JSON contract with `version: 1`, `baseUrl`, and all stages listed by
`constants.mjs`. Every stage uses an explicit mode. Managed, lifecycle, and workflow stages may
create server resources; reference, derived, and probe stages are read-only. Workflow stages
also declare submit observation, authoritative task lookup, and ordered approval steps whose
assignees are resolved from verified same-tenant accounts. The `verify` operation must expose an
`idPath` and an `evidenceFields` whitelist. Provisioning fails if the verified ID differs from the
lookup/create ID, if a required reference ID differs, or if the whitelist contains credential-like
fields. The `bpmTodos` stage declares `lookup`, `start`, `todoLookup`, `verify`, and `cleanup`; it is
rejected if a real process-start API and an authoritative pending-task query are absent.
The two tenant copies of each project role parse their permission codes and data scope from the
checked-in `db/seed.sql`. Seed parsing maps each permission to its direct menu ID without adding
hand-written directory IDs. Reconciliation reads the target tenant's package-trimmed
`/system/menu/list-all-simple` set, follows its real `parentId` chain, rejects missing package
members and an all-package grant, assigns the exact closure, and reads both menu IDs and data
scope back.
An `existing` lifecycle stage may transition an already verified entity but cannot create it.

An operation has this shape:

```json
{
  "path": "/project/material/create",
  "method": "POST",
  "idPath": "id",
  "requiredFields": ["materialCode", "materialName", "unit", "status"],
  "bodyTemplate": {
    "materialCode": "${item.materialCode}",
    "materialName": "${item.materialName}",
    "unit": "${item.unit}",
    "status": "${item.status}"
  }
}
```

Templates support `${item.field}`, `${ref:itemReferenceField}` for a server ID recorded by an
earlier stage, `${ref:itemReferenceField:resultField}` for another recorded response field,
`${refOr:item.optionalReferenceField:item.fallbackField}` for a recorded ID with a deterministic
plan fallback, `${secret:ENV_NAME}`, and `${secretRef:item.fieldContainingEnvName}`. A missing
value fails the stage. Secrets are resolved only at request time and are removed from persisted
state.

Lookup operations return either an array or a page selected by `listPath`. Zero matches creates
the object, one match reuses its server ID, and multiple matches fail. Each create operation must
return an authoritative ID through `idPath`. Paginated natural-key lookups always start at page
one, collect every page within the fixed budget, and apply exact matching only after collection.

A managed stage may declare idempotent `reconcile` operations that run after both create and
lookup. Before they run, the engine checkpoints the authoritative ID as a pending cleanup
resource. If a reconcile call fails, the next run looks up the same entity and replays only the
idempotent reconciliation instead of creating a duplicate.

Composite steps checkpoint intent before every request. A step with a read-only observer may
recover only after that observer proves the committed effect. A step without an observer uses
`failClosed`: if its response is lost after the intent is durably mirrored, a resumed run reports
an indeterminate outcome and never dispatches the request again. Knowledge rebuild and retrieval
use this rule because their APIs do not enforce an idempotency key; recovery is to collect the
failure evidence, destroy the isolated environment, and start a new run ID.

After the final stage succeeds, the runner derives `accounts.json`, `controls.json`, and
`fixtures.json` exclusively from recorded server IDs and verified evidence. It atomically writes
the files beside the external checkpoint and manifest. Runtime passwords are written only to the
two k6 account artifacts; they are never written to checkpoint or manifest. Partial stage runs do
not publish artifacts. Artifact construction also rejects a blocked completion target, a
cross-project fact reference, or completion evidence without `transitions.complete.completed`.

## Commands

Dry-run validates the entire API contract and prints only a redacted deterministic plan. It does
not access the network or write state:

```powershell
node script/trial-run/provisioning/cli.mjs --contract C:\trial\contract.json `
  --run-id trial-20260729abcd --dry-run
```

Real provisioning requires an external state directory and a runtime token:

- `TRIAL_ADMIN_TOKEN`: bootstrap administrator token with tenant-visit and mapped create/query/delete permissions.
- `TRIAL_ADMIN_USER_ID`: positive ID returned by `/system/user/profile/get` for that bootstrap token;
  the BPM API requires the authenticated deployer to remain one of each model's managers.
- `TRIAL_TENANT_PACKAGE_ID`: tenant package ID available to the bootstrap administrator.
- `TRIAL_TENANT_EXPIRE_TIME`: epoch milliseconds accepted by the repository's
  `TimestampLocalDateTimeDeserializer`, for example `1788191999000`.
- `TRIAL_PARTICIPANT_ADMIN_PASSWORD` and `TRIAL_CONTROL_ADMIN_PASSWORD`: runtime-only tenant administrator passwords.
- `TRIAL_PARTICIPANT_PASSWORD` and `TRIAL_CONTROL_PASSWORD`: runtime-only passwords for generated participant and control accounts.

Passwords must satisfy the backend 4-16 character constraint. None of these values is written to
the repository checkpoint or manifest.

```powershell
$env:TRIAL_ADMIN_TOKEN = '<runtime token>'
node script/trial-run/provisioning/cli.mjs --contract C:\trial\contract.json `
  --state-dir C:\trial\state --run-id trial-20260729abcd
```

Use `--from-stage` and `--through-stage` for a contiguous phase. Previous dependencies must
already exist in the same external checkpoint. Cleanup uses only recorded server resources,
runs in reverse creation order, skips reused objects, and checkpoints every successful deletion.
Contracts and other environment-cleanup resources are never voided or presented as API-deleted;
they are removed only when the approved one-time isolated stack is destroyed:

```powershell
node script/trial-run/provisioning/cli.mjs --contract C:\trial\contract.json `
  --state-dir C:\trial\state --run-id trial-20260729abcd --cleanup
```

Run the focused tests with:

```powershell
node --test script/trial-run/provisioning/tests/*.test.mjs
```
