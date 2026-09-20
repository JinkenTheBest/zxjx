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

test('receipt API forwards exact CRUD, confirm and reverse endpoints', async () => {
  const source = await readPcFile('src/api/project/outsourcing/receipt.ts')

  assertTokens(source, [
    'ProjectOutsourcingReceiptCreateReqVO',
    'ProjectOutsourcingReceiptUpdateReqVO',
    'ProjectOutsourcingReceiptItemReqVO',
    'ProjectOutsourcingReceiptConsumptionMappingReqVO',
    'ProjectOutsourcingReceiptPageReqVO extends PageParam',
    'ProjectOutsourcingReceiptVO',
    'getReceiptPage',
    'getReceipt',
    'createReceipt',
    'updateReceipt',
    'deleteReceipt',
    'confirmReceipt',
    'reverseReceipt'
  ])
  assert.match(source, /interface ProjectOutsourcingReceiptCreateReqVO \{[^}]*remark: string/)
  assert.match(source, /interface ProjectOutsourcingReceiptUpdateReqVO \{[^}]*remark: string/)
  assert.match(
    source,
    /request\.get<PageResult<ProjectOutsourcingReceiptVO\[]>>\(\{\s*url: '\/project\/outsourcing\/receipt\/page',\s*params\s*\}\)/
  )
  assert.match(
    source,
    /request\.get<ProjectOutsourcingReceiptVO>\(\{\s*url: '\/project\/outsourcing\/receipt\/get',\s*params: \{ id \}\s*\}\)/
  )
  assert.match(
    source,
    /request\.post<number>\(\{\s*url: '\/project\/outsourcing\/receipt\/create',\s*data\s*\}\)/
  )
  assert.match(
    source,
    /request\.put<boolean>\(\{\s*url: '\/project\/outsourcing\/receipt\/update',\s*data\s*\}\)/
  )
  for (const action of ['confirm', 'reverse']) {
    assert.match(
      source,
      new RegExp(
        `request\\.post<boolean>\\(\\{\\s*url: '/project/outsourcing/receipt/${action}',\\s*params: \\{ id \\},\\s*data: \\{ reason, requestId \\}\\s*\\}\\)`
      )
    )
  }
  assert.match(
    source,
    /request\.delete<boolean>\(\{\s*url: '\/project\/outsourcing\/receipt\/delete',\s*params: \{ id \},\s*data: \{ reason, requestId \}\s*\}\)/
  )
})

test('processing receipt helper enforces output, input and explicit mapping conservation', async () => {
  const {
    canSubmitReceiptDraft,
    getReceiptActions,
    normalizeActionReason,
    validateProcessingReceipt
  } = await importPcFile('src/views/project/outsourcing/receipt/quantity.ts')
  assert.deepEqual(getReceiptActions('DRAFT'), {
    edit: true,
    delete: true,
    confirm: true,
    reverse: false
  })
  assert.deepEqual(getReceiptActions('CONFIRMED'), {
    edit: false,
    delete: false,
    confirm: false,
    reverse: true
  })
  assert.deepEqual(getReceiptActions('REVERSED'), {
    edit: false,
    delete: false,
    confirm: false,
    reverse: false
  })
  assert.equal(normalizeActionReason('  到货确认  '), '到货确认')
  assert.throws(() => normalizeActionReason(''), /原因不能为空/)

  const valid = {
    availableOutputQuantity: '4.0000',
    processedOutputQuantity: '2.0000',
    availableInputQuantity: '3.0000',
    consumedInputQuantity: '1.2500',
    mappedInputQuantity: '1.2500'
  }
  assert.equal(validateProcessingReceipt(valid), undefined)
  assert.match(validateProcessingReceipt({ ...valid, processedOutputQuantity: '4.0001' }), /产出/)
  assert.match(
    validateProcessingReceipt({
      ...valid,
      consumedInputQuantity: '3.0001',
      mappedInputQuantity: '3.0001'
    }),
    /投入/
  )
  assert.match(validateProcessingReceipt({ ...valid, mappedInputQuantity: '1.2499' }), /映射/)
  assert.equal(
    validateProcessingReceipt({
      processedOutputQuantity: '2.0000',
      consumedInputQuantity: '1.2500',
      mappedInputQuantity: '1.2500'
    }),
    undefined
  )
  assert.match(
    validateProcessingReceipt({
      processedOutputQuantity: '2.00001',
      consumedInputQuantity: '1.2500',
      mappedInputQuantity: '1.2500'
    }),
    /格式/
  )
  assert.equal(canSubmitReceiptDraft('create', undefined), true)
  assert.equal(canSubmitReceiptDraft('update', undefined), false)
  assert.equal(canSubmitReceiptDraft('update', 61), true)
})

test('receipt action reason accepts 500 astral code points and validates the 501st', async () => {
  const source = await readPcFile('src/views/project/outsourcing/receipt/index.vue')
  const actionReasonInput = source.match(/<el-input\s+v-model="actionReason"[\s\S]*?\/>/)
  assert.ok(actionReasonInput, 'missing receipt action reason input')
  assert.doesNotMatch(actionReasonInput[0], /\bmaxlength=/)
  assert.doesNotMatch(actionReasonInput[0], /\bshow-word-limit\b/)

  const { normalizeActionReason } = await importPcFile(
    'src/views/project/outsourcing/receipt/quantity.ts'
  )
  const astralCodePoint = '😀'
  assert.equal(normalizeActionReason(astralCodePoint.repeat(500)), astralCodePoint.repeat(500))
  assert.throws(() => normalizeActionReason(astralCodePoint.repeat(501)), /500/)
})

test('receipt draft remark follows the 500 Unicode code point contract', async () => {
  const source = await readPcFile('src/views/project/outsourcing/receipt/index.vue')
  const remarkInput = source.match(/<el-input\s+v-model="formData\.remark"[\s\S]*?\/>/)
  assert.ok(remarkInput, 'missing receipt remark input')
  assert.doesNotMatch(remarkInput[0], /\bmaxlength=/)

  const { normalizeOutsourcingRemark } = await importPcFile(
    'src/views/project/outsourcing/shared/remark.ts'
  )
  const astralCodePoint = '😀'
  assert.equal(
    normalizeOutsourcingRemark(astralCodePoint.repeat(500), { required: true }),
    astralCodePoint.repeat(500)
  )
  assert.throws(() => normalizeOutsourcingRemark(astralCodePoint.repeat(501)), /500/)
  assert.match(source, /normalizeOutsourcingRemark/)
  assert.match(source, /required: true/)
})

test('repair receipt helper accepts only paired repaired returns within net issue', async () => {
  const { validateRepairReceipt } = await importPcFile(
    'src/views/project/outsourcing/receipt/quantity.ts'
  )
  const valid = {
    receiptItemType: 'REPAIRED_RETURN',
    returnOfItemId: 12,
    netIssuedQuantity: '2.0000',
    repairedReturnQuantity: '2.0000'
  }
  assert.equal(validateRepairReceipt(valid), undefined)
  assert.match(validateRepairReceipt({ ...valid, receiptItemType: 'PROCESSED_OUTPUT' }), /返修/)
  assert.match(validateRepairReceipt({ ...valid, returnOfItemId: undefined }), /配对/)
  assert.match(validateRepairReceipt({ ...valid, repairedReturnQuantity: '2.0001' }), /发料/)
})

test('receipt page gates draft mutations and reasoned transitions with canonical permissions', async () => {
  const source = await readPcFile('src/views/project/outsourcing/receipt/index.vue')

  assertTokens(source, [
    "defineOptions({ name: 'ProjectOutsourcingReceipt' })",
    'ProjectOutsourcingReceiptApi.getReceiptPage',
    'ProjectOutsourcingReceiptApi.getReceipt',
    'ProjectOutsourcingReceiptApi.confirmReceipt',
    'ProjectOutsourcingReceiptApi.reverseReceipt',
    "status === 'DRAFT'",
    'v-hasPermi="[\'project:outsourcing-receipt:create\']"',
    'v-hasPermi="[\'project:outsourcing-receipt:update\']"',
    'v-hasPermi="[\'project:outsourcing-receipt:delete\']"',
    'v-hasPermi="[\'project:outsourcing-receipt:confirm\']"',
    'v-hasPermi="[\'project:outsourcing-receipt:reverse\']"',
    'normalizeActionReason',
    'requestId',
    'PROCESSED_OUTPUT',
    'INPUT_CONSUMPTION',
    'UNUSED_INPUT_RETURN',
    'REPAIRED_RETURN'
  ])
  assert.match(
    source,
    /openEdit = async \(id: number\) => \{[\s\S]*?resetFormData\(\)[\s\S]*?getReceipt\(id\)/
  )
  assert.match(
    source,
    /:disabled="formSubmitting \|\| formLoading \|\| !canSubmitReceiptDraft\(formMode, formData\.id\)"/
  )
  assert.match(source, /requestId: formData\.requestId/)
  assert.match(source, /const requestId = actionRequestId\.value \|\| generateUUID\(\)/)
  assert.match(source, /path: '\/project\/stock-ledger'/)
  assert.doesNotMatch(source, /project:outsourcing:receipt:/)
})

test('receipt detail exposes mappings, linked ledgers, documents and persistent failures', async () => {
  const source = await readPcFile('src/views/project/outsourcing/receipt/index.vue')

  assertTokens(source, [
    'consumptionMappings',
    'sourceStockLedgerId',
    'targetStockLedgerId',
    'consumptionAllocationId',
    'outputCostAllocation',
    "const DOCUMENT_OBJECT_CODE = 'project_outsourcing_receipt'",
    '<ProjectPrintPreviewDialog',
    '<ProjectAttachmentPanel',
    'v-loading="loading"',
    'v-if="errorMessage"',
    'detailErrorMessage',
    '@click="getList"',
    ':loading="actionLoading"'
  ])
  assert.match(source, /detail\.value\?\.consumptionMappings/)
  assert.match(source, /detail\.value\?\.outputCostAllocations/)
  assert.doesNotMatch(source, /availableOutputQuantity: processedOutputQuantity/)
  assert.doesNotMatch(source, /availableInputQuantity: consumedInputQuantity/)
  assert.doesNotMatch(source, /catch\s*\([^)]*\)\s*\{\s*\}/)
})
