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

test('reconciliation API forwards exact CRUD, confirm and reverse endpoints', async () => {
  const source = await readPcFile('src/api/project/outsourcing/reconciliation.ts')

  assertTokens(source, [
    'ProjectOutsourcingReconciliationCreateReqVO',
    'ProjectOutsourcingReconciliationUpdateReqVO',
    'ProjectOutsourcingReconciliationChargeReqVO',
    'ProjectOutsourcingReconciliationLossReqVO',
    'ProjectOutsourcingReconciliationPageReqVO extends PageParam',
    'ProjectOutsourcingReconciliationVO',
    'getReconciliationPage',
    'getReconciliation',
    'createReconciliation',
    'updateReconciliation',
    'deleteReconciliation',
    'confirmReconciliation',
    'reverseReconciliation'
  ])
  assert.match(
    source,
    /interface ProjectOutsourcingReconciliationCreateReqVO \{[^}]*remark: string/
  )
  assert.match(
    source,
    /interface ProjectOutsourcingReconciliationUpdateReqVO \{[^}]*remark\?: string/
  )
  assert.match(
    source,
    /request\.get<PageResult<ProjectOutsourcingReconciliationVO\[]>>\(\{\s*url: '\/project\/outsourcing\/reconciliation\/page',\s*params\s*\}\)/
  )
  assert.match(
    source,
    /request\.get<ProjectOutsourcingReconciliationVO>\(\{\s*url: '\/project\/outsourcing\/reconciliation\/get',\s*params: \{ id \}\s*\}\)/
  )
  assert.match(
    source,
    /request\.post<number>\(\{\s*url: '\/project\/outsourcing\/reconciliation\/create',\s*data\s*\}\)/
  )
  assert.match(
    source,
    /request\.put<boolean>\(\{\s*url: '\/project\/outsourcing\/reconciliation\/update',\s*data\s*\}\)/
  )
  for (const action of ['confirm', 'reverse']) {
    assert.match(
      source,
      new RegExp(
        `request\\.post<boolean>\\(\\{\\s*url: '/project/outsourcing/reconciliation/${action}',\\s*params: \\{ id \\},\\s*data: \\{ reason, requestId \\}\\s*\\}\\)`
      )
    )
  }
  assert.match(
    source,
    /request\.delete<boolean>\(\{\s*url: '\/project\/outsourcing\/reconciliation\/delete',\s*params: \{ id \},\s*data: \{ reason, requestId \}\s*\}\)/
  )
})

test('calculation helper matches backend tax and payable formulas without binary floats', async () => {
  const {
    calculateTaxAmounts,
    calculatePayable,
    createRequestIdScope,
    getReconciliationActions,
    normalizeActionReason
  } = await importPcFile('src/views/project/outsourcing/reconciliation/calculation.ts')

  assert.deepEqual(getReconciliationActions('DRAFT'), {
    edit: true,
    delete: true,
    confirm: true,
    reverse: false
  })
  assert.deepEqual(getReconciliationActions('CONFIRMED'), {
    edit: false,
    delete: false,
    confirm: false,
    reverse: true
  })
  assert.deepEqual(getReconciliationActions('REVERSED'), {
    edit: false,
    delete: false,
    confirm: false,
    reverse: false
  })
  assert.equal(normalizeActionReason('  财务确认  '), '财务确认')
  assert.throws(() => normalizeActionReason(''), /原因不能为空/)
  assert.equal(normalizeActionReason('😀'.repeat(500)), '😀'.repeat(500))
  assert.throws(() => normalizeActionReason('😀'.repeat(501)), /500/)

  assert.deepEqual(calculateTaxAmounts('113.00', '13.00'), {
    grossAmount: '113.00',
    netAmount: '100.00',
    taxAmount: '13.00'
  })
  assert.deepEqual(calculateTaxAmounts('0.03', '50.00'), {
    grossAmount: '0.03',
    netAmount: '0.02',
    taxAmount: '0.01'
  })
  assert.equal(
    calculatePayable({
      serviceGrossAmount: '113.00',
      vendorLossDeduction: '10.00',
      adjustmentAmount: '-3.00'
    }),
    '100.00'
  )
  assert.throws(
    () =>
      calculatePayable({
        serviceGrossAmount: '1.00',
        vendorLossDeduction: '2.00',
        adjustmentAmount: '0.00'
      }),
    /应付.*不能小于 0/
  )

  let sequence = 0
  const requestIds = createRequestIdScope(() => `request-${++sequence}`)
  assert.equal(requestIds.get(), 'request-1')
  assert.equal(requestIds.get(), 'request-1', 'failed retries must reuse the request id')
  requestIds.clear()
  assert.equal(requestIds.get(), 'request-2', 'success or closing starts a new request scope')
})

test('quantity helper validates every input item without order-level offsetting', async () => {
  const { validateReconciliationInputQuantities } = await importPcFile(
    'src/views/project/outsourcing/reconciliation/calculation.ts'
  )
  const balanced = [
    {
      orderItemId: 11,
      netIssuedQuantity: '10.0000',
      netConsumedQuantity: '6.0000',
      netUnusedReturnQuantity: '1.0000',
      netRepairedReturnQuantity: '0.0000',
      companyLossQuantity: '2.0000',
      vendorLossQuantity: '1.0000'
    }
  ]
  assert.deepEqual(validateReconciliationInputQuantities('PROCESSING', balanced), [])

  const offsetting = [
    { ...balanced[0], orderItemId: 11, companyLossQuantity: '1.0000' },
    { ...balanced[0], orderItemId: 12, companyLossQuantity: '3.0000' }
  ]
  assert.deepEqual(validateReconciliationInputQuantities('PROCESSING', offsetting), [
    '订单项 11 数量守恒不成立：净发料应等于净消耗、未用退回与损耗之和',
    '订单项 12 数量守恒不成立：净发料应等于净消耗、未用退回与损耗之和'
  ])

  assert.deepEqual(
    validateReconciliationInputQuantities('REPAIR', [
      {
        orderItemId: 21,
        netIssuedQuantity: '3.0000',
        netConsumedQuantity: '0.0000',
        netUnusedReturnQuantity: '0.0000',
        netRepairedReturnQuantity: '2.5000',
        companyLossQuantity: '0.2500',
        vendorLossQuantity: '0.2500'
      }
    ]),
    []
  )
})

test('reconciliation create remark is required and follows the 500 Unicode code point contract', async () => {
  const source = await readPcFile('src/views/project/outsourcing/reconciliation/index.vue')
  const remarkInput = source.match(/<el-input\s+v-model="formData\.remark"[\s\S]*?\/>/)
  assert.ok(remarkInput, 'missing reconciliation remark input')
  assert.doesNotMatch(remarkInput[0], /\bmaxlength=/)
  assert.doesNotMatch(remarkInput[0], /\bshow-word-limit\b/)

  const { normalizeOutsourcingRemark } = await importPcFile(
    'src/views/project/outsourcing/shared/remark.ts'
  )
  const astralCodePoint = '😀'
  assert.equal(
    normalizeOutsourcingRemark(astralCodePoint.repeat(500), { required: true }),
    astralCodePoint.repeat(500)
  )
  assert.throws(() => normalizeOutsourcingRemark(astralCodePoint.repeat(501)), /500/)
  assert.throws(() => normalizeOutsourcingRemark(' \u3000 ', { required: true }), /备注不能为空/)
  assert.match(source, /normalizeOutsourcingRemark/)
  assert.match(source, /required: formMode\.value === 'create'/)
})

test('reconciliation displays the full billed quantity while money stays at two decimals', async () => {
  const { formatQuantityDisplay, formatDecimalDisplay } = await importPcFile('src/utils/numberDisplay.mjs')
  assert.equal(formatQuantityDisplay('0.6250'), '0.625')
  assert.equal(formatQuantityDisplay('0.0001'), '0.0001')
  assert.equal(formatQuantityDisplay('1e-4'), '0.0001')
  assert.equal(formatQuantityDisplay(null, '—'), '—')
  assert.equal(formatDecimalDisplay('0.6250'), '0.62')
})

test('reconciliation page permits draft edits only and uses canonical action permissions', async () => {
  const source = await readPcFile('src/views/project/outsourcing/reconciliation/index.vue')

  assertTokens(source, [
    "defineOptions({ name: 'ProjectOutsourcingReconciliation' })",
    'ProjectOutsourcingReconciliationApi.getReconciliationPage',
    'ProjectOutsourcingReconciliationApi.getReconciliation',
    'ProjectOutsourcingReconciliationApi.confirmReconciliation',
    'ProjectOutsourcingReconciliationApi.reverseReconciliation',
    "status === 'DRAFT'",
    'v-hasPermi="[\'project:outsourcing-reconciliation:create\']"',
    'v-hasPermi="[\'project:outsourcing-reconciliation:update\']"',
    'v-hasPermi="[\'project:outsourcing-reconciliation:delete\']"',
    'v-hasPermi="[\'project:outsourcing-reconciliation:confirm\']"',
    'v-hasPermi="[\'project:outsourcing-reconciliation:reverse\']"',
    'normalizeActionReason',
    'draftRequestIds.get()',
    'actionRequestIds.get()',
    'draftRequestIds.clear()',
    'actionRequestIds.clear()'
  ])
  assert.doesNotMatch(source, /project:outsourcing:reconciliation:/)
})

test('reconciliation detail exposes frozen facts, ledger links, documents and persistent failures', async () => {
  const source = await readPcFile('src/views/project/outsourcing/reconciliation/index.vue')

  assertTokens(source, [
    'serviceGrossAmount',
    'serviceNetAmount',
    'serviceTaxAmount',
    'companyLossCost',
    'vendorLossDeduction',
    'adjustmentAmount',
    'payableAmount',
    'cancelSnapshots',
    'inputQuantityFacts',
    'lossAllocations',
    'stockLedgers',
    'costLedgers',
    'reverseSourceId',
    'operationLogs',
    'actionName',
    'operatorUserId',
    'operateTime',
    "const DOCUMENT_OBJECT_CODE = 'project_outsourcing_reconciliation'",
    '<ProjectPrintPreviewDialog',
    '<ProjectAttachmentPanel',
    'v-loading="loading"',
    'v-if="errorMessage"',
    'detailErrorMessage',
    '@click="getList"',
    ':loading="actionLoading"'
  ])
  assert.doesNotMatch(source, /detail\.netIssuedQuantity/)
  assert.doesNotMatch(source, /operatorName/)
  assert.doesNotMatch(source, /catch\s*\([^)]*\)\s*\{\s*\}/)
})
