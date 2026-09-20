import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import { dirname, resolve } from 'node:path'
import test from 'node:test'
import { fileURLToPath, pathToFileURL } from 'node:url'

const pcRoot = resolve(dirname(fileURLToPath(import.meta.url)), '../../..')
const readPcFile = (relativePath) => readFile(resolve(pcRoot, relativePath), 'utf8')
const importPcFile = (relativePath) => import(pathToFileURL(resolve(pcRoot, relativePath)).href)

const assertTokens = (source, tokens) => {
  for (const token of tokens) assert.ok(source.includes(token), `missing token: ${token}`)
}

test('order API forwards the exact CRUD, release and cancel contracts', async () => {
  const source = await readPcFile('src/api/project/outsourcing/order.ts')

  assertTokens(source, [
    'ProjectOutsourcingOrderPageReqVO extends PageParam',
    'ProjectOutsourcingOrderItemSaveReqVO',
    'ProjectOutsourcingOrderSaveReqVO',
    'ProjectOutsourcingOrderVO',
    'getOrderPage',
    'getOrder',
    'createOrder',
    'updateOrder',
    'deleteOrder',
    'releaseOrder',
    'cancelOrder'
  ])
  assert.match(
    source,
    /request\.get<PageResult<ProjectOutsourcingOrderVO\[]>>\(\{\s*url: '\/project\/outsourcing\/order\/page',\s*params\s*\}\)/
  )
  assert.match(
    source,
    /request\.get<ProjectOutsourcingOrderVO>\(\{\s*url: '\/project\/outsourcing\/order\/get',\s*params: \{ id \}\s*\}\)/
  )
  assert.match(
    source,
    /request\.post<number>\(\{\s*url: '\/project\/outsourcing\/order\/create',\s*data\s*\}\)/
  )
  assert.match(
    source,
    /request\.put<boolean>\(\{\s*url: '\/project\/outsourcing\/order\/update',\s*data\s*\}\)/
  )
  for (const action of ['releaseOrder', 'cancelOrder']) {
    assert.match(
      source,
      new RegExp(`${action}: async \\(id: number, reason: string, requestId: string\\)`)
    )
  }
  assert.match(source, /deleteOrder: async \(id: number, reason: string, requestId: string\)/)
  assert.match(
    source,
    /request\.delete<boolean>\(\{\s*url: '\/project\/outsourcing\/order\/delete',\s*params: \{ id \},\s*data: \{ reason, requestId \}\s*\}\)/
  )
  assert.match(
    source,
    /request\.post<boolean>\(\{\s*url: '\/project\/outsourcing\/order\/release',\s*params: \{ id \},\s*data: \{ reason, requestId \}\s*\}\)/
  )
  assert.match(
    source,
    /request\.post<boolean>\(\{\s*url: '\/project\/outsourcing\/order\/cancel',\s*params: \{ id \},\s*data: \{ reason, requestId \}\s*\}\)/
  )
})

test('order actions keep every DRAFT command and manage one request ID per intent', async () => {
  const {
    createOrderActionRequestLifecycle,
    getOrderActions,
    normalizeOrderActionReason,
    submitOrderAction
  } = await importPcFile('src/views/project/outsourcing/order/actions.ts')

  assert.deepEqual(getOrderActions('DRAFT'), {
    edit: true,
    delete: true,
    release: true,
    cancel: true
  })
  assert.deepEqual(getOrderActions('RELEASED'), {
    edit: false,
    delete: false,
    release: false,
    cancel: true
  })
  for (const status of [
    'IN_PROGRESS',
    'PARTIALLY_RECEIVED',
    'PENDING_RECONCILIATION',
    'RECONCILED',
    'CANCELLED'
  ]) {
    const actions = getOrderActions(status)
    assert.equal(actions.edit, false)
    assert.equal(actions.delete, false)
    assert.equal(actions.release, false)
  }
  assert.equal(normalizeOrderActionReason('  计划调整  '), '计划调整')
  assert.throws(() => normalizeOrderActionReason(''), /原因不能为空/)
  assert.equal(normalizeOrderActionReason('😀'.repeat(500)), '😀'.repeat(500))
  assert.throws(() => normalizeOrderActionReason('😀'.repeat(501)), /500/)

  const generated = ['order-1', 'order-2', 'order-3', 'order-4']
  const lifecycle = createOrderActionRequestLifecycle(() => generated.shift())
  assert.equal(lifecycle.begin(), 'order-1')
  const attempts = []
  await assert.rejects(
    lifecycle.run(async (requestId) => {
      attempts.push(requestId)
      throw new Error('network failed')
    }),
    /network failed/
  )
  await lifecycle.run(async (requestId) => attempts.push(requestId))
  assert.deepEqual(attempts, ['order-1', 'order-1'], 'a failed retry must reuse the intent ID')
  assert.throws(() => lifecycle.current(), /请求 ID/)
  assert.equal(lifecycle.begin(), 'order-2', 'success must make the next intent use a new ID')
  lifecycle.finish()
  assert.throws(() => lifecycle.current(), /请求 ID/)
  assert.equal(lifecycle.begin(), 'order-3', 'cancel must make the next intent use a new ID')
  assert.equal(lifecycle.begin(), 'order-4', 'opening a new intent must replace the prior ID')
  lifecycle.finish()
  assert.throws(() => lifecycle.current(), /请求 ID/)

  const calls = []
  let rejectRelease = true
  const api = {
    deleteOrder: async (...args) => calls.push(['delete', ...args]),
    releaseOrder: async (...args) => {
      calls.push(['release', ...args])
      if (rejectRelease) throw new Error('network failed')
    },
    cancelOrder: async (...args) => calls.push(['cancel', ...args])
  }
  const actionLifecycle = createOrderActionRequestLifecycle(() => 'order-action-id')
  actionLifecycle.begin()
  await assert.rejects(
    submitOrderAction(api, actionLifecycle, 'release', 21, '  发布原因  '),
    /network failed/
  )
  rejectRelease = false
  await submitOrderAction(api, actionLifecycle, 'release', 21, '  发布原因  ')
  actionLifecycle.begin()
  await submitOrderAction(api, actionLifecycle, 'cancel', 22, '  取消原因  ')
  actionLifecycle.begin()
  await submitOrderAction(api, actionLifecycle, 'delete', 23, '  删除原因  ')
  assert.deepEqual(calls, [
    ['release', 21, '发布原因', 'order-action-id'],
    ['release', 21, '发布原因', 'order-action-id'],
    ['cancel', 22, '取消原因', 'order-action-id'],
    ['delete', 23, '删除原因', 'order-action-id']
  ])
})

test('order helper aligns item count and decimal validation with the backend contract', async () => {
  const { validateOrderItems } = await importPcFile(
    'src/views/project/outsourcing/order/actions.ts'
  )
  const input = {
    id: 11,
    itemRole: 'INPUT',
    materialId: 7,
    unit: 'kg',
    plannedQuantity: '2.0000',
    settlementBasis: 'FIXED',
    taxIncludedUnitPrice: '99999999999999.99',
    taxRate: '100.0000'
  }
  const processed = {
    id: 12,
    itemRole: 'OUTPUT',
    materialId: 8,
    unit: '件',
    plannedQuantity: '1.0000',
    settlementBasis: 'PROCESSED_OUTPUT',
    taxIncludedUnitPrice: '0.00',
    taxRate: '0.0000'
  }
  assert.equal(validateOrderItems('PROCESSING', [input, processed]), undefined)
  assert.match(validateOrderItems('PROCESSING', [input]), /产出/)
  assert.match(
    validateOrderItems('PROCESSING', [{ ...input, plannedQuantity: '0' }, processed]),
    /数量.*大于 0/
  )
  assert.match(
    validateOrderItems('PROCESSING', [{ ...input, plannedQuantity: '1.00000' }, processed]),
    /18,4/
  )
  assert.match(
    validateOrderItems('PROCESSING', [
      { ...input, plannedQuantity: '100000000000000.0000' },
      processed
    ]),
    /18,4/
  )
  assert.match(
    validateOrderItems('PROCESSING', [{ ...input, taxIncludedUnitPrice: '-0.01' }, processed]),
    /单价.*不能小于 0/
  )
  assert.match(
    validateOrderItems('PROCESSING', [
      { ...input, taxIncludedUnitPrice: '100000000000000.00' },
      processed
    ]),
    /16,2/
  )
  assert.match(
    validateOrderItems('PROCESSING', [{ ...input, taxIncludedUnitPrice: '0.001' }, processed]),
    /16,2/
  )
  assert.match(
    validateOrderItems('PROCESSING', [{ ...input, taxRate: '-0.0001' }, processed]),
    /0.*100/
  )
  assert.match(
    validateOrderItems('PROCESSING', [{ ...input, taxRate: '100.0001' }, processed]),
    /0.*100/
  )
  assert.match(
    validateOrderItems('PROCESSING', [{ ...input, taxRate: '1.00000' }, processed]),
    /整数最多 3 位.*小数最多 4 位/
  )
  const tooManyItems = Array.from({ length: 51 }, (_, index) => ({
    ...(index === 0 ? input : processed),
    id: index + 1
  }))
  assert.match(validateOrderItems('PROCESSING', tooManyItems), /1.*50/)

  const repairInput = { ...input, materialId: 9, unit: '件', plannedQuantity: '3.0000' }
  const repairOutput = {
    ...processed,
    id: 13,
    materialId: 9,
    unit: 'kg',
    plannedQuantity: '3.0000',
    returnOfItemId: 11,
    settlementBasis: 'REPAIRED_RETURN'
  }
  assert.equal(
    validateOrderItems('REPAIR', [repairInput, repairOutput]),
    undefined,
    'unit is not submitted and must not block saving'
  )
  assert.match(
    validateOrderItems('REPAIR', [repairInput, { ...repairOutput, materialId: 10 }]),
    /物料/
  )
  assert.match(
    validateOrderItems('REPAIR', [repairInput, { ...repairOutput, plannedQuantity: '2.9999' }]),
    /数量/
  )
  assert.match(
    validateOrderItems('REPAIR', [repairInput, { ...repairOutput, returnOfItemId: 99 }]),
    /配对/
  )
})

test('order save payload preserves either one-sided planned date', async () => {
  const { buildOrderSaveData } = await importPcFile(
    'src/views/project/outsourcing/order/actions.ts'
  )
  const baseForm = {
    orderNo: ' O-100 ',
    projectId: 1,
    planApprovalId: 2,
    vendorId: 3,
    orderType: 'PROCESSING',
    remark: '',
    items: [
      {
        id: 11,
        itemRole: 'INPUT',
        materialId: 7,
        unit: 'kg',
        plannedQuantity: '2.0000',
        settlementBasis: 'FIXED',
        taxIncludedUnitPrice: '1.00',
        taxRate: '13.0000'
      }
    ]
  }

  const startOnly = buildOrderSaveData({ ...baseForm, plannedStartDate: '2026-08-01' })
  assert.equal(startOnly.plannedStartDate, '2026-08-01')
  assert.equal(startOnly.plannedEndDate, undefined)
  assert.equal(startOnly.items[0].unit, undefined, 'display-only unit must not enter the payload')

  const endOnly = buildOrderSaveData({ ...baseForm, plannedEndDate: '2026-08-31' })
  assert.equal(endOnly.plannedStartDate, undefined)
  assert.equal(endOnly.plannedEndDate, '2026-08-31')
})

test('order page wires snapshots, canonical permissions, documents and persistent failures', async () => {
  const page = await readPcFile('src/views/project/outsourcing/order/index.vue')
  const form = await readPcFile('src/views/project/outsourcing/order/OrderForm.vue')

  assertTokens(page, [
    "defineOptions({ name: 'ProjectOutsourcingOrder' })",
    'ProjectOutsourcingOrderApi.getOrderPage',
    'ProjectOutsourcingOrderApi.getOrder',
    'getOrderActions',
    'planName',
    'vendorCodeSnapshot',
    'vendorNameSnapshot',
    'createOrderActionRequestLifecycle',
    'orderActionRequest.begin()',
    'submitOrderAction(',
    'orderActionRequest.finish()',
    'v-hasPermi="[\'project:outsourcing-order:create\']"',
    'v-hasPermi="[\'project:outsourcing-order:update\']"',
    'v-hasPermi="[\'project:outsourcing-order:delete\']"',
    'v-hasPermi="[\'project:outsourcing-order:release\']"',
    'v-hasPermi="[\'project:outsourcing-order:cancel\']"',
    "const DOCUMENT_OBJECT_CODE = 'project_outsourcing_order'",
    '<ProjectPrintPreviewDialog',
    '<ProjectAttachmentPanel',
    'v-loading="loading"',
    'v-if="errorMessage"',
    '@click="getList"'
  ])
  assert.doesNotMatch(page, /orderActionRequest\.current\(\)/)
  assertTokens(form, [
    'validateOrderItems',
    'PROCESSING',
    'REPAIR',
    'INPUT',
    'OUTPUT',
    'buildOrderSaveData',
    'v-model="formData.plannedStartDate"',
    'v-model="formData.plannedEndDate"'
  ])
  assert.doesNotMatch(form, /type="daterange"|plannedDates/)
  assert.doesNotMatch(
    await readPcFile('src/views/project/outsourcing/order/actions.ts'),
    /unitsMatch/
  )
  assert.doesNotMatch(`${page}\n${form}`, /project:outsourcing:order:/)
  assert.doesNotMatch(`${page}\n${form}`, /catch\s*\([^)]*\)\s*\{\s*\}/)
})

test('order plan selector only offers approved outsourcing plans from the selected project', async () => {
  const form = await readPcFile('src/views/project/outsourcing/order/OrderForm.vue')
  const selector = await readPcFile(
    'src/views/project/outsourcing/components/ProjectPlanApprovalSelect.vue'
  )

  assert.match(form, /:model-value="formData\.projectId"/)
  assert.match(form, /@update:model-value="handleProjectChange"/)
  assert.match(form, /:project-id="formData\.projectId"/)
  assert.match(form, /:disabled="!formData\.projectId"/)
  assert.match(selector, /projectId\?: string/)
  assert.match(selector, /projectId: props\.projectId/)
  assert.match(selector, /planType: 'outsourcing'/)
  assert.match(selector, /status: 'approved'/)
})
