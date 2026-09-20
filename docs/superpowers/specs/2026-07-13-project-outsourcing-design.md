# Project Outsourcing Subproject Design

## 1. Decision and scope

This design implements the approved MC-10 option A: physical material leaves an internal warehouse and enters a vendor-scoped virtual warehouse. Partial receipts move material or products back to an internal or finished-goods warehouse. Remaining loss is explicitly reconciled before the order can close.

The work is an independent `outsourcing` bounded context inside `yudao-module-project`. It must not add outsourcing branches to ordinary product inbound/outbound services, plan approval service, or the existing universal cost ledger service.

### Goals

- Support processing and repair outsourcing orders gated by an approved outsourcing plan.
- Represent custody stock in `outsourcing:<vendorId>` virtual warehouses.
- Support issues, partial processed receipts, repaired returns, unused-input returns, input consumption, and explicit loss reconciliation.
- Persist price, tax, payable, stock, cost, reversal, operator, and audit facts.
- Make confirmation, callback, and reversal idempotent and transactionally safe.
- Enforce tenant and project data permission before exposing an order or child document.
- Integrate with generic printing and attachments through existing adapters.

### Non-goals

- No H5 outsourcing workflow in this phase.
- No supplier-master synchronization with optional ERP or MES modules.
- No purchase-order, invoice, payment, accounts-payable, or tax-credit workflow.
- No automatic quantity allocation by an AI model.
- No deletion or mutation of confirmed facts; correction uses reversal.

## 2. Domain boundaries

### Outsourcing context

Owns vendors, orders, order items, issue documents, receipt documents, reconciliation, loss allocation, command deduplication, and status policies.

```text
controller/admin/outsourcing
dal/dataobject/outsourcing
dal/mysql/outsourcing
enums/outsourcing
service/outsourcing
service/outsourcing/policy
```

Controllers validate transport concerns and permissions only. Application services orchestrate aggregates. Deterministic status, quantity, tax, and reversal rules live in policies or calculators.

### Plan context

Provides a read/validation port that locks and validates `project_plan_approval` at order release:

- same tenant and project;
- `plan_type = 'outsourcing'`;
- `status = 'approved'`;
- not deleted.

Draft creation may reference a plan, but release repeats the locked validation. Outsourcing never changes the plan.

### Inventory context

Adds `ProjectStockBatchPostingService`, a narrow atomic posting port with `postBatch(ProjectStockBatchPostReqDTO)`. The request carries idempotency metadata and every positive and negative `ProjectStockMutationDTO` leg for a document. A normal transfer is one negative and one positive leg for the same material; processing output, input consumption, and loss are explicit single-sided legs in the same batch. Outsourcing never implements a document by calling public decrease/increase operations item by item.

The transfer service:

- normalizes `null projectId` to `0` consistently;
- creates missing balance rows before locking;
- sorts all unique `(materialId, projectId, warehouseCode)` keys, performs idempotent missing-row inserts one by one in that exact order, then locks and rereads all rows in the same order;
- rejects insufficient current or available source quantity;
- changes current and available quantities together;
- writes one ledger per mutation with a distinct idempotency key;
- accepts explicit unit cost and amount already determined by the outsourcing allocation policy;
- writes each reverse mutation with a unique link to its original ledger;
- fails the transaction when a required write does not affect exactly one row.

### Cost context

Adds `ProjectCostLedgerPostingService`, a narrow signed-posting port. It receives explicit source, cost type, amount, date, idempotency key, and optional reverse source. It does not calculate outsourcing quantities or tax.

`project_cost_ledger` gains `idempotency_key`, `reverse_flag`, and `reverse_source_id`. Original rows use source type `outsourcing_reconciliation`; reverse rows use `outsourcing_reconciliation_reverse`. Original rows are immutable. Reversal posts a negative linked row. Non-null `idempotency_key` is tenant-unique and non-null `reverse_source_id` is tenant-unique so one original cost row can be reversed at most once.

### Shared adapters

- Four `ProjectPrintObjectAdapter` implementations expose order, issue, receipt, and reconciliation snapshots.
- Four `ProjectAttachmentObjectAdapter` implementations use `project_outsourcing_order`, `project_outsourcing_issue`, `project_outsourcing_receipt`, and `project_outsourcing_reconciliation`.
- `ProjectOperationLogService` records release, cancel, confirm, reverse, reconciliation, and draft deletion with complete snapshots.

## 3. Core model

All tables contain repository-standard audit columns, `deleted`, and `tenant_id`. Confirmed documents are never deleted.

### Vendor

`project_outsourcing_vendor` stores tenant-unique `vendor_code`, name, status, contact, tax number, default tax rate, and remark. Updates never rewrite historical order snapshots.

### Order and items

`project_outsourcing_order` stores tenant-unique order number, project, plan, vendor, immutable vendor snapshots, `PROCESSING|REPAIR` type, CNY currency, status, dates, release facts, reconciliation time, cancel reason, and remark.

`project_outsourcing_order_item` stores `INPUT|OUTPUT` role, optional `return_of_item_id`, material snapshots, planned/cancelled quantity, `settlement_basis`, settlement quantity, tax-included unit price, tax rate, and remark. `settlement_basis` is `FIXED`, `PROCESSED_OUTPUT`, or `REPAIRED_RETURN`; the selected basis, quantity, price, and tax rate are frozen at release.

All quantities are positive with scale 4 and monetary facts use scale 2. Every order has an input. Processing requires an output. Repair requires paired input/output rows of the same material and unit: the OUTPUT row points to the INPUT through `return_of_item_id`, and both planned quantities and units are equal.

### Issue

`project_outsourcing_issue` stores immutable `project_id` in addition to order, status, confirmation/reversal facts, reason, and request ID. `order_id` and `project_id` are derived by the service from the locked order; create/update requests do not accept `project_id`, and update requests do not accept either identity. Items reference INPUT order items and freeze material snapshots, positive quantity, source warehouse, and source/target ledger IDs. At confirmation, unit cost is copied from `project_material.reference_price` after material rows are locked by ascending material ID; clients cannot submit the frozen inventory unit cost.

### Receipt

`project_outsourcing_receipt` stores immutable service-derived `order_id` and `project_id` and mirrors issue lifecycle facts. Requests cannot mutate either identity. Receipt item type is one of:

- `PROCESSED_OUTPUT`: add output material to a target warehouse;
- `INPUT_CONSUMPTION`: remove processing input from the virtual warehouse;
- `UNUSED_INPUT_RETURN`: move input from virtual to internal warehouse;
- `REPAIRED_RETURN`: reference the paired OUTPUT item and move the corresponding INPUT material from virtual to internal warehouse.

Processed output and its declared input-consumption rows confirm in one transaction. For multiple outputs, the request explicitly maps each output receipt item to its consumption allocations. The server freezes `output_receipt_item_id -> consumption_allocation`, verifies allocated quantities and amounts exactly equal this receipt's total consumption, and never invents a ratio. Rounding remainder is assigned only to the highest output receipt item ID.

Draft output-to-consumption declarations are persisted as ordered, tenant-isolated rows in `project_outsourcing_receipt_consumption_mapping`; they are never stored as JSON or accepted only at confirmation time. Only `PROCESSED_OUTPUT` rows may own mappings. Draft updates replace the persisted mapping set transactionally, confirmation locks and consumes that set, and reversal uses the frozen confirmation allocations rather than recalculating from the draft mapping. There are no `consumptionWeight` or `serviceFeeWeight` inputs.

A physical target warehouse is authorized when any non-deleted stock-balance row exists for the same tenant, project, and normalized physical warehouse code, regardless of material or current quantity. The target material may create its first balance row there. Physical warehouse codes normalize to uppercase and `outsourcing:<vendorId>` is never a valid physical target.

Only `PROCESSED_OUTPUT` service fees are capitalized into produced inventory. At receipt confirmation, the released output order item provides the frozen quantity, tax-included unit price, and tax rate. The service computes and freezes line-level service gross/net/tax once, using cumulative-delta rounding so all partial receipts sum exactly to the released line facts. Cumulative confirmed non-reversed receipt quantity and service amounts may not exceed the released output line.

`project_outsourcing_output_cost_allocation` stores output receipt item, source consumption allocation, allocated input quantity/cost, output quantity, service gross/net/tax, frozen output unit cost, and rounding adjustment. For each output, rows are ordered by `consumption_allocation_id`; only the highest-ID row stores that output's complete service gross/net/tax and rounding remainder, while all earlier rows store zero for those four amounts. Output quantity and unit cost may repeat as frozen output facts, so aggregate queries count them once per output. Its unique keys prevent one source allocation amount from being assigned twice. `FIXED` and `REPAIRED_RETURN` service fees are project-period costs only and never enter output inventory valuation.

### Reconciliation

`project_outsourcing_reconciliation` stores immutable service-derived `order_id` and `project_id`, status, aggregated tax-included/excluded service amounts, tax, company loss cost, positive vendor loss deduction, signed adjustment, payable, confirmation/reversal facts, request ID, and remark. Requests cannot mutate either identity. An `active_slot` is `1` for a non-deleted DRAFT/CONFIRMED row and null after REVERSED; unique `(order_id, active_slot, tenant_id)` enforces at most one active reconciliation. Reconciliation item snapshots store `cancelled_qty_before` and `cancelled_qty_delta` so reversal restores the exact prior value.

Charge rows classify `SERVICE_FEE`, `LOSS_DEDUCTION`, or `OTHER_ADJUSTMENT` and store settlement basis, related order item, quantity, tax-included unit price, tax rate, gross amount, net amount, and tax amount. `OTHER_ADJUSTMENT` is a non-tax signed line. `LOSS_DEDUCTION` is a positive non-tax amount and must reference one `VENDOR` loss row; total deduction equals the referenced vendor-loss amount exactly. Loss rows reference INPUT items and store quantity, `COMPANY|VENDOR` responsibility, reason, frozen unit cost, and amount.

Every virtual-warehouse outflow, including processing consumption, unused return, repaired return, and reconciliation loss, creates FIFO allocation rows against confirmed issue items. An allocation freezes source issue item, source stock ledger, quantity, unit cost, and amount. Reversal restores exactly those allocations rather than recalculating current FIFO.

### Command deduplication

`project_outsourcing_command_dedup` stores request ID, action, business ID, request hash, and result ID with unique `(tenant_id, request_id, action)`.

The first command inserts a `PENDING` dedup row before aggregate locks. On unique conflict, it locks the existing row and compares action, business ID, and a stable request hash built from trimmed strings, normalized decimals, sorted keys, and deterministic JSON. `SUCCEEDED` with the same hash returns the original result; a different hash fails; a still-active competing `PENDING` request waits on the row lock and then observes the committed result. The dedup row is in the business transaction, so failure rolls it back. A different request against an already completed transition fails with a state error.

## 4. Inventory semantics

Virtual warehouse code is exactly `outsourcing:<vendorId>`. Vendor rename or disablement does not change it.

### Processing

1. Issue moves stock from internal warehouse to vendor virtual warehouse.
2. Processed receipt adds finished goods and consumes explicitly declared virtual input.
3. Unused-input return moves virtual input back to an internal warehouse.
4. Reconciliation removes remaining virtual quantity as explicit loss.

For each input item:

```text
0 <= net issued <= planned quantity - cancelled quantity
net consumed + net unused return <= net issued
net issued = net consumed + net unused return + company loss + vendor loss
```

For each output item:

```text
0 <= net processed receipt
net processed receipt <= planned quantity - cancelled quantity
```

### Repair

1. Issue moves the repair item to the virtual warehouse.
2. Repaired return references the paired OUTPUT and moves the INPUT material back to an internal warehouse.
3. Reconciliation explicitly removes any item that cannot return.

```text
0 <= net repaired return <= net issued
net issued = net repaired return + company loss + vendor loss
```

Here, `net` means confirmed minus reversed facts. Every issue and receipt confirmation checks the inequalities before writing; reconciliation closes them to equalities. Reconciliation freezes unissued or unproduced planned balance into `cancelled_qty`. No issue or receipt is allowed after reconciliation confirmation.

FIFO allocation determines every virtual outflow cost. For processed output, inventory unit cost is:

```text
(allocated consumed-input cost + allocated tax-excluded service fee) / processed output quantity
```

The allocation is frozen per receipt item with HALF_UP monetary rounding and a final-line rounding adjustment. Inventory ledger amount is an inventory valuation fact; project profit/cost reports continue to sum `project_cost_ledger` only and do not add inventory ledger amounts again.

## 5. Price, tax, and cost

Tax is deterministic:

```text
taxExcluded = taxIncluded / (1 + taxRate / 100), HALF_UP scale 2
taxAmount = taxIncluded - taxExcluded
```

Each taxable charge line persists all three values; header totals are sums of lines and never the source for reverse calculation. Tax rate is between 0 and 100 inclusive. `FIXED` settles the released fixed quantity, `PROCESSED_OUTPUT` settles confirmed non-reversed output quantity, and `REPAIRED_RETURN` settles confirmed non-reversed repaired-return quantity.

For `PROCESSED_OUTPUT`, reconciliation charge lines copy and aggregate the already frozen output-cost allocation gross/net/tax facts; they never recalculate them. Confirmation requires:

```text
sum(non-reversed output allocation service net) = capitalizable tax-excluded service fee
```

Receipt confirmation also requires the cumulative left side not to exceed the released line maximum. Receipt or reconciliation reversal recomputes the equation from remaining non-reversed facts. This single source of truth prevents partial-receipt and final-reconciliation rounding drift.

Reconciliation confirmation posts:

- `outsourcing_service`: tax-excluded service amount;
- `outsourcing_loss`: company-responsible frozen loss cost;
- `outsourcing_adjustment`: signed non-tax adjustment.

Vendor-responsible loss is a positive non-tax payable deduction linked one-to-one with vendor loss facts, not project loss cost. Recoverable tax is not project cost. `OTHER_ADJUSTMENT` is signed, non-tax, and carries a required reason.

```text
payable = tax-included service - vendor loss deduction + signed adjustment
```

A mismatch fails before writes.

`payable` must be non-negative. A negative commercial claim is outside this subproject and cannot be hidden as a negative payable.

## 6. State machines

### Order

```text
DRAFT -> RELEASED -> IN_PROGRESS -> PARTIALLY_RECEIVED
                         |                 |
                         +-----------------+-> PENDING_RECONCILIATION -> RECONCILED
DRAFT -> CANCELLED
RELEASED -> CANCELLED  (only with no confirmed child fact)
```

Only `DRAFT` orders and items may be edited or deleted. Release freezes project, plan, vendor and vendor snapshots, type, currency, every item, settlement basis, quantity, price, and tax rate. Status is recalculated from locked, confirmed, non-reversed children. Controllers cannot assign it. First issue enters `IN_PROGRESS`; first partial receipt enters `PARTIALLY_RECEIVED`; closable quantity equations enter `PENDING_RECONCILIATION`.

Issue, receipt, and reconciliation each use `DRAFT -> CONFIRMED -> REVERSED`. Only drafts may be updated or deleted.

### Reversal order

1. reconciliation;
2. receipts in reverse confirmation order;
3. issues in reverse confirmation order.

Reconciliation reversal posts linked costs whose amount is the exact arithmetic negation of each original cost, restores loss to the virtual warehouse, and restores every item `cancelled_qty` from the recorded before/delta facts. This means a negative original adjustment reverses to a positive amount; reversals are not hard-coded negative. Receipt reversal removes returned/produced stock and restores consumed input. Issue reversal finally moves virtual stock to the original source warehouse.

After any reversal, order status is recomputed only from remaining non-reversed children. A reversed reconciliation remains as history; a new reconciliation may be drafted when the order is again closable. A database constraint and locked service check allow at most one non-reversed reconciliation per order.

If later consumption makes target stock insufficient, reversal fails atomically. No path may manufacture negative stock or reverse only a header.

## 7. Locking and transactions

Canonical lock order is:

1. insert-or-lock command dedup row;
2. approved plan row when relevant;
3. vendor row;
4. outsourcing order;
5. child document;
6. order items ascending by ID;
7. material rows ascending by material ID, then freeze reference prices;
8. stock keys sorted by `(materialId, projectId, warehouseCode)`;
9. source cost ledgers ascending by ID.

A child command reads only enough to discover `order_id`, then locks in canonical order and rereads facts. It verifies `child.order_id = order.id` and `child.project_id = order.project_id`; mismatch fails explicitly before side effects. Confirmation/reversal includes deduplication, transition, stock/cost ledgers, status, and operation log in one MySQL transaction.

## 8. Permissions and data scope

```text
project:outsourcing-vendor:{query,create,update,delete}
project:outsourcing-order:{query,create,update,delete,release,cancel}
project:outsourcing-issue:{query,create,update,delete,confirm,reverse}
project:outsourcing-receipt:{query,create,update,delete,confirm,reverse}
project:outsourcing-reconciliation:{query,create,update,delete,confirm,reverse}
```

Order, issue, receipt, and reconciliation headers are registered in `ProjectResourceDataPermissionRule`. Child mappers are loaded only through a visible header or authorized project.

Seed defaults grant draft preparation to `project_purchase`, issue/receipt confirmation to `project_prod_admin`, reconciliation confirmation to `project_finance`, and release/cancel to `project_leader`. Java checks permission codes, not role names.

Roles that print also receive the existing `project:print-template:query`. Roles that read or mutate attachments receive the existing `project:attachment:{query,create,delete}` as applicable. UI checks these real common permissions in addition to outsourcing permissions. Print and attachment adapters first load the project-scoped outsourcing header, so an object ID cannot bypass data permission.

Vendor logical delete requires a nonblank 500-code-point reason, audit log, and zero order references. A referenced vendor can only be disabled.

## 9. API, PC UI, printing, and attachments

Admin APIs use `/project/outsourcing/*`. Confirm, cancel, draft delete, and reverse reasons are trimmed, required, and limited to 500 Unicode code points before any query or lock. Commands always propagate the login user ID.

Independent PC work surfaces cover vendors, orders, issues, receipts, and reconciliation. They show plan/vendor snapshots, quantity reconciliation, linked ledgers, operation history, printing, and attachments. Action visibility follows permission codes. No H5 route is added.

## 10. Explicit failures

The transaction fails without partial effects for:

- cross-project or non-outsourcing plan;
- plan not approved or vendor disabled at release;
- insufficient stock or over-issue/receipt;
- issued input above its planned remaining quantity or any receipt/consumption above confirmed net issue;
- invalid repair pairing or missing processing consumption;
- unbalanced loss, tax, or payable equation;
- same idempotency key with different payload;
- invalid state or reversal order;
- missing reverse-source ledger;
- unauthorized project/action;
- any required persistence operation affecting an unexpected row count.

Empty catches, default-success fallbacks, and partial status updates are prohibited.

## 11. Migration

- `db/schema.sql` is fresh-install authority; provide a repeatable upgrade migration.
- Add outsourcing tables only to the project schema, not optional ERP/MES schemas.
- Extend cost ledger after checking duplicate source/idempotency facts; add tenant-unique non-null idempotency and reverse-source indexes.
- Add a tenant-unique non-null reverse-source index to `project_stock_ledger`, after a migration precheck proves no original ledger has multiple reverse rows.
- Existing cost rows remain legacy non-reversal rows.
- Existing stock balances and ledgers are not rewritten.
- Vendor snapshots preserve history independently of future master-data decisions.
- Seed import is idempotent and does not overwrite runtime role state.

## 12. Verification gates

Unit tests cover transition tables, processing/repair equations, tax rounding, FIFO loss allocation, request hashing, and reversal order. Service tests cover plan/vendor gates, lock order, exact row counts, audit snapshots, stock/cost idempotency, and rollback. Controller and data-permission tests cover every permission and all four project-scoped headers.

Real MySQL acceptance executes:

```text
approved outsourcing plan
-> release processing order
-> issue 10 from internal to vendor virtual warehouse
-> receive processed output while consuming 6
-> return 2 unused input
-> reconcile 2 loss
-> post service/loss/adjustment costs
-> reverse reconciliation, receipts, and issue in order
```

It checks balances, every ledger before/after quantity, order status, tax/payable/cost amounts, reverse links, and operation logs. A repair partial-return flow is also required.

Failures cover cross-project access, unapproved plan, insufficient stock, over-receipt, unbalanced loss, same-key/different-payload callback, unauthorized role, wrong reversal order, and consumed target stock. Tests prove no partial rows or balance changes remain.

Real MySQL concurrency gates also run:

- two same-key/same-payload confirmations concurrently return the same result and create one fact set;
- two issues compete for the same insufficient source balance;
- receipt competes with reconciliation;
- confirmation competes with reversal;
- vendor disable competes with order release from the same initially active vendor.

Final assertions require virtual warehouse quantity zero, internal warehouses restored to baseline after complete reversal, positive and reverse costs summing to zero, one unique reverse link per original stock/cost ledger, and no orphan child/allocation rows.

O-T12-S1 is complete only after independent specification review. O-T12-S2 must turn this design into an exact implementation plan before production code.
