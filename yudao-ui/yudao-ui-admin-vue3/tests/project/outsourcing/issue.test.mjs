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

test('issue API forwards exact endpoints without client-owned project or frozen cost fields', async () => {
  const source = await readPcFile('src/api/project/outsourcing/issue.ts')

  assertTokens(source, [
    'ProjectOutsourcingIssueCreateReqVO',
    'ProjectOutsourcingIssueUpdateReqVO',
    'ProjectOutsourcingIssuePageReqVO extends PageParam',
    'ProjectOutsourcingIssueVO',
    'getIssuePage',
    'getIssue',
    'createIssue',
    'updateIssue',
    'deleteIssue',
    'confirmIssue',
    'reverseIssue'
  ])
  assert.match(source, /interface ProjectOutsourcingIssueCreateReqVO \{[^}]*remark: string/)
  assert.match(source, /interface ProjectOutsourcingIssueUpdateReqVO \{[^}]*remark\?: string/)
  assert.match(
    source,
    /request\.get<PageResult<ProjectOutsourcingIssueVO\[]>>\(\{\s*url: '\/project\/outsourcing\/issue\/page',\s*params\s*\}\)/
  )
  assert.match(
    source,
    /request\.get<ProjectOutsourcingIssueVO>\(\{\s*url: '\/project\/outsourcing\/issue\/get',\s*params: \{ id \}\s*\}\)/
  )
  assert.match(
    source,
    /request\.post<number>\(\{\s*url: '\/project\/outsourcing\/issue\/create',\s*data\s*\}\)/
  )
  assert.match(
    source,
    /request\.put<boolean>\(\{\s*url: '\/project\/outsourcing\/issue\/update',\s*data\s*\}\)/
  )
  for (const action of ['confirm', 'reverse']) {
    assert.match(
      source,
      new RegExp(
        `request\\.post<boolean>\\(\\{\\s*url: '/project/outsourcing/issue/${action}',\\s*params: \\{ id \\},\\s*data: \\{ reason, requestId \\}\\s*\\}\\)`
      )
    )
  }
  assert.match(
    source,
    /request\.delete<boolean>\(\{\s*url: '\/project\/outsourcing\/issue\/delete',\s*params: \{ id \},\s*data: \{ reason, requestId \}\s*\}\)/
  )
  const createBlock = source.slice(
    source.indexOf('export interface ProjectOutsourcingIssueCreateReqVO'),
    source.indexOf('export interface ProjectOutsourcingIssueUpdateReqVO')
  )
  assert.doesNotMatch(createBlock, /projectId|unitCost|sourceStockLedgerId|targetStockLedgerId/)
})

test('issue helper gates draft actions, reasons and remaining planned quantity', async () => {
  const { canSubmitIssueDraft, getIssueActions, normalizeActionReason, validateIssueQuantity } =
    await importPcFile('src/views/project/outsourcing/issue/quantity.ts')
  assert.deepEqual(getIssueActions('DRAFT'), {
    edit: true,
    delete: true,
    confirm: true,
    reverse: false
  })
  assert.deepEqual(getIssueActions('CONFIRMED'), {
    edit: false,
    delete: false,
    confirm: false,
    reverse: true
  })
  assert.deepEqual(getIssueActions('REVERSED'), {
    edit: false,
    delete: false,
    confirm: false,
    reverse: false
  })
  assert.equal(normalizeActionReason('  确认发料  '), '确认发料')
  assert.throws(() => normalizeActionReason(' \u3000 '), /原因不能为空/)

  const base = {
    plannedQuantity: '10.0000',
    cancelledQuantity: '1.0000',
    confirmedNetQuantity: '6.0000'
  }
  assert.equal(validateIssueQuantity({ ...base, draftQuantity: '3.0000' }), undefined)
  assert.match(validateIssueQuantity({ ...base, draftQuantity: '3.0001' }), /剩余可发数量/)
  assert.match(validateIssueQuantity({ ...base, draftQuantity: '0.0000' }), /大于 0/)
  assert.match(validateIssueQuantity({ ...base, draftQuantity: '-0.0001' }), /大于 0/)
  assert.match(validateIssueQuantity({ ...base, draftQuantity: '0.00001' }), /格式/)
  assert.equal(canSubmitIssueDraft('create', undefined), true)
  assert.equal(canSubmitIssueDraft('update', undefined), false)
  assert.equal(canSubmitIssueDraft('update', 41), true)
})

test('issue action reason accepts 500 astral code points and validates the 501st', async () => {
  const source = await readPcFile('src/views/project/outsourcing/issue/index.vue')
  const actionReasonInput = source.match(/<el-input\s+v-model="actionReason"[\s\S]*?\/>/)
  assert.ok(actionReasonInput, 'missing issue action reason input')
  assert.doesNotMatch(actionReasonInput[0], /\bmaxlength=/)
  assert.doesNotMatch(actionReasonInput[0], /\bshow-word-limit\b/)

  const { normalizeActionReason } = await importPcFile(
    'src/views/project/outsourcing/issue/quantity.ts'
  )
  const astralCodePoint = '😀'
  assert.equal(normalizeActionReason(astralCodePoint.repeat(500)), astralCodePoint.repeat(500))
  assert.throws(() => normalizeActionReason(astralCodePoint.repeat(501)), /500/)
})

test('issue draft remark follows the 500 Unicode code point contract', async () => {
  const source = await readPcFile('src/views/project/outsourcing/issue/index.vue')
  const remarkInput = source.match(/<el-input\s+v-model="formData\.remark"[\s\S]*?\/>/)
  assert.ok(remarkInput, 'missing issue remark input')
  assert.doesNotMatch(remarkInput[0], /\bmaxlength=/)

  const { normalizeOutsourcingRemark } = await importPcFile(
    'src/views/project/outsourcing/shared/remark.ts'
  )
  const astralCodePoint = '😀'
  assert.equal(normalizeOutsourcingRemark(astralCodePoint.repeat(500)), astralCodePoint.repeat(500))
  assert.throws(() => normalizeOutsourcingRemark(astralCodePoint.repeat(501)), /500/)
  assert.throws(() => normalizeOutsourcingRemark(' \u3000 ', { required: true }), /备注不能为空/)
  assert.match(source, /normalizeOutsourcingRemark/)
  assert.match(source, /required: formMode\.value === 'create'/)
})

test('shared quantity parser preserves DECIMAL(18,4) exactly', async () => {
  const { toScaledQuantity } = await importPcFile('src/views/project/shared/quantity.mjs')

  assert.equal(toScaledQuantity('99999999999999.9999'), 999999999999999999n)
  assert.equal(toScaledQuantity('0.0001'), 1n)
  assert.throws(() => toScaledQuantity('0.00001'), /decimal places/i)
  assert.throws(() => toScaledQuantity('9007199254740993.0000'), /DECIMAL\(18,4\)/)
})

test('issue page permits draft edits only and requires reasoned confirm/reverse dialogs', async () => {
  const source = await readPcFile('src/views/project/outsourcing/issue/index.vue')

  assertTokens(source, [
    "defineOptions({ name: 'ProjectOutsourcingIssue' })",
    'ProjectOutsourcingIssueApi.getIssuePage',
    'ProjectOutsourcingIssueApi.getIssue',
    'ProjectOutsourcingIssueApi.confirmIssue',
    'ProjectOutsourcingIssueApi.reverseIssue',
    "status === 'DRAFT'",
    'v-hasPermi="[\'project:outsourcing-issue:create\']"',
    'v-hasPermi="[\'project:outsourcing-issue:update\']"',
    'v-hasPermi="[\'project:outsourcing-issue:delete\']"',
    'v-hasPermi="[\'project:outsourcing-issue:confirm\']"',
    'v-hasPermi="[\'project:outsourcing-issue:reverse\']"',
    'normalizeActionReason',
    'requestId',
    "const DOCUMENT_OBJECT_CODE = 'project_outsourcing_issue'",
    '<ProjectPrintPreviewDialog',
    '<ProjectAttachmentPanel'
  ])
  assert.match(
    source,
    /openEdit = async \(id: number\) => \{[\s\S]*?resetFormData\(\)[\s\S]*?getIssue\(id\)/
  )
  assert.match(
    source,
    /:disabled="formSubmitting \|\| formLoading \|\| !canSubmitIssueDraft\(formMode, formData\.id\)"/
  )
  assert.match(source, /requestId: formData\.requestId/)
  assert.match(source, /const requestId = actionRequestId\.value \|\| generateUUID\(\)/)
  assert.match(source, /path: '\/project\/stock-ledger'/)
  assert.doesNotMatch(source, /project:outsourcing:issue:/)
})

test('issue detail exposes quantity reconciliation, both ledger links and persistent failures', async () => {
  const source = await readPcFile('src/views/project/outsourcing/issue/index.vue')

  assertTokens(source, [
    'plannedQuantity',
    'cancelledQuantity',
    'confirmedNetQuantity',
    'remainingIssueQuantity',
    'sourceStockLedgerId',
    'targetStockLedgerId',
    'v-loading="loading"',
    'v-if="errorMessage"',
    'detailLoading',
    'detailErrorMessage',
    '@click="getList"',
    ':loading="actionLoading"'
  ])
  assert.doesNotMatch(source, /catch\s*\([^)]*\)\s*\{\s*\}/)
})
