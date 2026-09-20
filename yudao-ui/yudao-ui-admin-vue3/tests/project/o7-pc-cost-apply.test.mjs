import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import { dirname, resolve } from 'node:path'
import test from 'node:test'
import { fileURLToPath, pathToFileURL } from 'node:url'

const projectRoot = resolve(dirname(fileURLToPath(import.meta.url)), '../../../..')
const pcRoot = resolve(projectRoot, 'yudao-ui/yudao-ui-admin-vue3')
const readProjectFile = (relativePath) => readFile(resolve(projectRoot, relativePath), 'utf8')
const readPcFile = (relativePath) => readFile(resolve(pcRoot, relativePath), 'utf8')

const assertTokens = (source, tokens) => {
  for (const token of tokens) assert.ok(source.includes(token), `missing token: ${token}`)
}

test('seed resolves the canonical O7 cost application component', async () => {
  const seed = await readProjectFile('db/seed.sql')
  assert.ok(seed.includes("'project/costApply/index'"))
})

test('cost application API matches every real controller method and payload shape', async () => {
  const source = await readPcFile('src/api/project/costApply/index.ts')
  assertTokens(source, [
    'ProjectCostApplyPageReqVO extends PageParam',
    'ProjectCostApplySaveReqVO',
    'ProjectCostApplyChangeReqVO',
    'ProjectCostApplyVO',
    'amount: string',
    'request.get<PageResult<ProjectCostApplyVO[]>>',
    "url: '/project/cost-apply/page', params",
    "url: '/project/cost-apply/get', params: { id }",
    "url: '/project/cost-apply/version-chain', params: { id }",
    "url: '/project/cost-apply/create', data",
    "url: '/project/cost-apply/update', data",
    "url: '/project/cost-apply/delete', params: { id }",
    "url: '/project/cost-apply/submit', data",
    "url: '/project/cost-apply/change', data"
  ])
  assert.doesNotMatch(source, /amount:\s*string\s*\|\s*number/)
  assert.match(source, /getCostApplyPage:[\s\S]*?request\.get/)
  assert.match(source, /getCostApplyVersionChain:[\s\S]*?request\.get/)
  assert.match(source, /createCostApply:[\s\S]*?request\.post/)
  assert.match(source, /updateCostApply:[\s\S]*?request\.put/)
  assert.match(source, /deleteCostApply:[\s\S]*?request\.delete/)
  assert.match(source, /submitCostApply:[\s\S]*?request\.post/)
  assert.match(source, /changeCostApply:[\s\S]*?request\.post/)
})

test('cost application page wires query, details, versions and permission-gated actions', async () => {
  const source = await readPcFile('src/views/project/costApply/index.vue')
  const formSource = await readPcFile('src/views/project/costApply/CostApplyForm.vue')
  const featureSource = `${source}\n${formSource}`
  assertTokens(source, [
    "defineOptions({ name: 'ProjectCostApply' })",
    'ProjectCostApplyApi.getCostApplyPage',
    'ProjectCostApplyApi.getCostApply',
    'ProjectCostApplyApi.getCostApplyVersionChain',
    'ProjectCostApplyApi.deleteCostApply',
    'ProjectCostApplyApi.submitCostApply',
    'createLatestRequest',
    'queryParams.applyNo',
    'queryParams.projectId',
    'queryParams.costType',
    'queryParams.approvalStatus',
    'queryParams.aiRiskLevel',
    '<Pagination',
    '@pagination="getList"',
    'v-if="errorMessage"',
    '@click="getList"',
    '<CostApplyForm',
    "v-hasPermi=\"['project:cost-apply:create']\"",
    "v-hasPermi=\"['project:cost-apply:update']\"",
    "v-hasPermi=\"['project:cost-apply:delete']\"",
    'canUseDraftActions(row)',
    'canChangeCostApply(row)',
    '确认删除费用申请',
    '删除后不可恢复',
    '确认提交费用申请',
    '提交后将进入审批流程',
    '确认变更费用申请',
    '原版本将废弃并创建、提交新版本',
    ':disabled="actionLoadingId !== undefined"'
  ])
  assert.match(source, /onSuccess: \(data: PageResult<ProjectCostApplyVO\[]>\)/)
  assertTokens(featureSource, [
    'ProjectCostApplyApi.changeCostApply',
    '确认变更费用申请',
    '原版本将废弃并创建、提交新版本',
    'formatCostAmount'
  ])
  assert.doesNotMatch(source, /Number\(amount\)|\.toFixed\(/)
  assert.doesNotMatch(featureSource, /catch\s*\([^)]*\)\s*\{\s*\}/)
})

test('cost application form validates required backend fields and decimal limits', async () => {
  const source = await readPcFile('src/views/project/costApply/CostApplyForm.vue')
  assertTokens(source, [
    "import ApplicantDeptFields from '@/components/ApplicantDeptFields/index.vue'",
    '<ApplicantDeptFields',
    'v-model:user-id="formData.applicantUserId"',
    'v-model:dept-id="formData.applicantDeptId"',
    ':disabled="formMode === \'change\'"',
    'ProjectCostApplyApi.getCostApply',
    'ProjectCostApplyApi.createCostApply',
    'ProjectCostApplyApi.updateCostApply',
    'ProjectCostApplyApi.changeCostApply',
    'applyNo:',
    'projectId:',
    'applicantUserId:',
    'applicantDeptId:',
    'costType:',
    'amount:',
    'occurDate:',
    'isValidCostAmount',
    'inputmode="decimal"',
    'maxlength="19"',
    '最多 16 位整数和 2 位小数',
    '请填写新的申请单号',
    "formMode.value === 'change' ? undefined : detail.applyNo",
    'runCostApplySubmission',
    'submitState.submitting',
    ':disabled="formLoading || submitState.submitting',
    'finally',
    'emit(\'success\')'
  ])
  assert.doesNotMatch(source, /申请人用户 ID|申请部门 ID/)
  assert.doesNotMatch(source, /catch\s*\([^)]*\)\s*\{\s*\}/)
})

test('cost amount validation is exact across DECIMAL(18,2) boundaries', async () => {
  const { formatCostAmount, isValidCostAmount } = await import(
    pathToFileURL(resolve(pcRoot, 'src/views/project/costApply/costApplyActions.mjs')).href
  )

  for (const amount of ['0.01', '1', '1.2', '1.23', '9999999999999999.99']) {
    assert.equal(isValidCostAmount(amount), true, `${amount} should be valid`)
  }
  for (const amount of [
    '', '0', '0.00', '-0.01', '01', '1.234', '1e3', '9999999999999999.999',
    '10000000000000000', '10000000000000000.00'
  ]) {
    assert.equal(isValidCostAmount(amount), false, `${amount} should be invalid`)
  }

  assert.equal(formatCostAmount('1'), '1.00')
  assert.equal(formatCostAmount('1.2'), '1.20')
  assert.equal(formatCostAmount('1.23'), '1.23')
  assert.equal(formatCostAmount('9999999999999999.99'), '9999999999999999.99')
})

test('cost application submission locks before async validation and ignores a rapid second click', async () => {
  const { runCostApplySubmission } = await import(
    pathToFileURL(resolve(pcRoot, 'src/views/project/costApply/costApplyActions.mjs')).href
  )
  const submitState = { submitting: false }
  let releaseValidation
  const validation = new Promise((resolvePromise) => {
    releaseValidation = resolvePromise
  })
  let requests = 0

  const first = runCostApplySubmission(submitState, async () => {
    await validation
    requests += 1
  })
  const second = await runCostApplySubmission(submitState, async () => {
    requests += 1
  })

  assert.equal(submitState.submitting, true)
  assert.equal(second, false)
  releaseValidation()
  assert.equal(await first, true)
  assert.equal(requests, 1)
  assert.equal(submitState.submitting, false)
})

test('cost application state guards exactly mirror service preconditions', async () => {
  const { canChangeCostApply, canUseDraftActions } = await import(
    pathToFileURL(resolve(pcRoot, 'src/views/project/costApply/costApplyActions.mjs')).href
  )

  assert.equal(canUseDraftActions({ approvalStatus: 'draft', processInstanceId: undefined }), true)
  assert.equal(canUseDraftActions({ approvalStatus: 'draft', processInstanceId: '' }), true)
  assert.equal(canUseDraftActions({ approvalStatus: 'draft', processInstanceId: 'process-1' }), false)
  assert.equal(canUseDraftActions({ approvalStatus: 'processing', processInstanceId: '' }), false)

  assert.equal(canChangeCostApply({ approvalStatus: 'processing', processInstanceId: 'process-1' }), true)
  assert.equal(canChangeCostApply({ approvalStatus: 'processing', processInstanceId: '' }), false)
  assert.equal(canChangeCostApply({ approvalStatus: 'draft', processInstanceId: 'process-1' }), false)
})

test('confirmed action treats only dialog cancellation as no-op and propagates API failures', async () => {
  const { runCostApplyAction } = await import(
    pathToFileURL(resolve(pcRoot, 'src/views/project/costApply/costApplyActions.mjs')).href
  )

  let requests = 0
  let successes = 0
  const canceled = await runCostApplyAction({
    confirm: async () => {
      throw 'cancel'
    },
    request: async () => {
      requests += 1
    },
    onSuccess: async () => {
      successes += 1
    }
  })
  assert.equal(canceled, false)
  assert.equal(requests, 0)
  assert.equal(successes, 0)

  const succeeded = await runCostApplyAction({
    confirm: async () => undefined,
    request: async () => {
      requests += 1
    },
    onSuccess: async () => {
      successes += 1
    }
  })
  assert.equal(succeeded, true)
  assert.equal(requests, 1)
  assert.equal(successes, 1)

  const apiError = new Error('request failed')
  await assert.rejects(
    runCostApplyAction({
      confirm: async () => undefined,
      request: async () => {
        throw apiError
      },
      onSuccess: async () => {
        successes += 1
      }
    }),
    apiError
  )
  assert.equal(successes, 1)

  const unknownDialogError = new Error('dialog crashed')
  await assert.rejects(
    runCostApplyAction({
      confirm: async () => {
        throw unknownDialogError
      },
      request: async () => undefined
    }),
    unknownDialogError
  )
})
