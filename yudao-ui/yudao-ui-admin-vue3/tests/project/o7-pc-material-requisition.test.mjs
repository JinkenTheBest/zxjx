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

test('seed resolves the canonical material requisition page', async () => {
  const seed = await readProjectFile('db/seed.sql')
  assert.ok(seed.includes("'project/materialRequisition/index'"))
  assert.ok(seed.includes("'ProjectMaterialRequisition'"))
})

test('material requisition API declares the frozen methods, URLs and string ID contracts', async () => {
  const source = await readPcFile('src/api/project/materialRequisition/index.ts')
  assertTokens(source, [
    'ProjectMaterialRequisitionPageReqVO extends PageParam',
    'ProjectMaterialRequisitionItemSaveReqVO',
    'ProjectMaterialRequisitionSaveReqVO',
    'ProjectMaterialRequisitionUpdateReqVO',
    'ProjectMaterialRequisitionVO',
    'getRequisitionPage',
    'getRequisition',
    'getVersionChain',
    'createRequisition',
    'updateRequisition',
    'deleteRequisition',
    'submitRequisition'
  ])
  assert.match(source, /request\.get<PageResult<ProjectMaterialRequisitionVO\[]>>\(\{\s*url: '\/project\/material-requisition\/page',\s*params\s*\}\)/)
  assert.match(source, /request\.get<ProjectMaterialRequisitionVO>\(\{\s*url: '\/project\/material-requisition\/get',\s*params: \{ id \}\s*\}\)/)
  assert.match(source, /request\.get<ProjectMaterialRequisitionVO\[]>\(\{\s*url: '\/project\/material-requisition\/version-chain',\s*params: \{ id \}\s*\}\)/)
  assert.match(source, /request\.post<string>\(\{\s*url: '\/project\/material-requisition\/create',\s*data: savePayload\(data\)\s*\}\)/)
  assert.match(source, /request\.put<boolean>\(\{\s*url: '\/project\/material-requisition\/update',\s*data: savePayload\(data\)\s*\}\)/)
  assert.match(source, /request\.delete<boolean>\(\{\s*url: '\/project\/material-requisition\/delete',\s*params: \{ id \}\s*\}\)/)
  assert.match(source, /request\.post<boolean>\(\{\s*url: '\/project\/material-requisition\/submit',\s*data\s*\}\)/)
  assert.doesNotMatch(source, /changeRequisition|ProjectMaterialRequisitionChangeReqVO|material-requisition\/change/)
})

test('material requisition rules are deterministic for statuses and DECIMAL quantities', async () => {
  const moduleUrl = pathToFileURL(
    resolve(pcRoot, 'src/views/project/materialRequisition/materialRequisitionRules.mjs')
  ).href
  const { getRequisitionActions, validateRequisitionItems } = await import(moduleUrl)

  assert.deepEqual(getRequisitionActions({ approvalStatus: 'draft', latestFlag: true, availableActions: ['EDIT', 'DELETE', 'SUBMIT'] }), {
    edit: true,
    delete: true,
    submit: true,
    withdraw: false,
    change: false
  })
  assert.deepEqual(getRequisitionActions({ approvalStatus: 'processing', latestFlag: true, availableActions: ['WITHDRAW', 'CHANGE'] }), {
    edit: false,
    delete: false,
    submit: false,
    withdraw: true,
    change: false
  })
  assert.deepEqual(getRequisitionActions({ approvalStatus: 'processing', latestFlag: false }), {
    edit: false,
    delete: false,
    submit: false,
    withdraw: false,
    change: false
  })
  assert.deepEqual(getRequisitionActions({ approvalStatus: 'confirmed', latestFlag: true }), {
    edit: false,
    delete: false,
    submit: false,
    withdraw: false,
    change: false
  })

  assert.equal(
    validateRequisitionItems([{ materialId: 9, qty: '0.1000', unitPrice: '0.20' }]),
    undefined
  )
  assert.equal(validateRequisitionItems([]), '至少需要一条领料明细')
  assert.equal(
    validateRequisitionItems([{ materialId: undefined, qty: '1.0000', unitPrice: '2.00' }]),
    '第 1 条明细请选择物料'
  )
  assert.equal(
    validateRequisitionItems([{ materialId: 9, qty: '0.0000', unitPrice: '2.00' }]),
    '第 1 条明细的数量必须大于 0'
  )
  assert.equal(
    validateRequisitionItems([{ materialId: 9, qty: '1.0000', unitPrice: '-0.01' }]),
    undefined, '历史申请报价不再参与新领料校验'
  )
  assert.equal(
    validateRequisitionItems([{ materialId: 9, qty: '', unitPrice: '2.00' }]),
    '第 1 条明细的数量格式不正确'
  )
  assert.equal(
    validateRequisitionItems([{ materialId: 9, qty: 'not-a-number', unitPrice: '2.00' }]),
    '第 1 条明细的数量格式不正确'
  )
  assert.equal(
    validateRequisitionItems([{ materialId: 9, qty: '1.0000', unitPrice: 'oops' }]),
    undefined, '申请报价字段应忽略并从请求白名单移除'
  )
})

test('action rule type contract accepts response rows with an optional latest flag', async () => {
  const source = await readPcFile(
    'src/views/project/materialRequisition/materialRequisitionRules.mjs'
  )
  assert.match(
    source,
    /@param \{\{ approvalStatus: string, latestFlag\?: boolean \}\} requisition/
  )
})

test('DECIMAL payloads preserve all 18 digits and reject database overflow', async () => {
  const moduleUrl = pathToFileURL(
    resolve(pcRoot, 'src/views/project/materialRequisition/materialRequisitionRules.mjs')
  ).href
  const { buildRequisitionItemPayloads, validateRequisitionItems } = await import(moduleUrl)
  const items = [
    {
      id: 7,
      materialId: 9,
      qty: '99999999999999.9999',
      unitPrice: '1.00',
      remark: '  保留原值  '
    },
    {
      id: 8,
      materialId: 10,
      qty: '1.0000',
      unitPrice: '9999999999999999.99',
      remark: ''
    }
  ]

  assert.equal(validateRequisitionItems(items), undefined)
  const payload = buildRequisitionItemPayloads(items)
  assert.equal(payload[0].qty, '99999999999999.9999')
  assert.equal(Object.hasOwn(payload[0], 'unitPrice'), false)
  assert.equal(payload[0].remark, '保留原值')
  assert.equal(payload[1].qty, '1.0000')
  assert.equal(Object.hasOwn(payload[1], 'unitPrice'), false)
  assert.equal(validateRequisitionItems([{ ...items[0], qty: '100000000000000.0000' }]), '第 1 条明细的数量超出 DECIMAL(18,4) 范围')
  assert.equal(validateRequisitionItems([{ ...items[0], unitPrice: '10000000000000000.00' }]), undefined)
  assert.equal(
    validateRequisitionItems([{ ...items[0], qty: '1.0000', unitPrice: '9999999999999999.99' }]),
    undefined
  )
  assert.equal(
    validateRequisitionItems([{ ...items[0], qty: '1.0001', unitPrice: '9999999999999999.99' }]),
    undefined, '数量有效时旧报价不能阻止草稿保存'
  )
})

test('atomic action lock covers deferred confirmation and permits only one request', async () => {
  const moduleUrl = pathToFileURL(
    resolve(pcRoot, 'src/views/project/materialRequisition/materialRequisitionRules.mjs')
  ).href
  const { createAtomicActionLock } = await import(moduleUrl)
  const lock = createAtomicActionLock()
  const sessionId = lock.startSession()
  let resolveConfirm
  const confirm = new Promise((resolve) => {
    resolveConfirm = resolve
  })
  let requests = 0
  const action = () =>
    lock.run({
      sessionId,
      action: async () => {
        await confirm
        requests += 1
      }
    })

  const first = action()
  const second = await action()
  assert.equal(second.started, false)
  assert.equal(requests, 0)
  resolveConfirm()
  const firstResult = await first
  assert.deepEqual(firstResult, { started: true, current: true, value: undefined })
  assert.equal(requests, 1)
})

test('starting a reopened form session makes the old request completion stale', async () => {
  const moduleUrl = pathToFileURL(
    resolve(pcRoot, 'src/views/project/materialRequisition/materialRequisitionRules.mjs')
  ).href
  const { createAtomicActionLock } = await import(moduleUrl)
  const lock = createAtomicActionLock()
  let resolveOld
  const oldRequest = new Promise((resolve) => {
    resolveOld = resolve
  })
  const oldSessionId = lock.startSession()
  const oldRun = lock.run({ sessionId: oldSessionId, action: () => oldRequest })

  const reopenedSessionId = lock.startSession()
  const reopenedRun = await lock.run({
    sessionId: reopenedSessionId,
    action: async () => 'new result'
  })
  resolveOld('old result')
  const oldResult = await oldRun

  assert.deepEqual(reopenedRun, { started: true, current: true, value: 'new result' })
  assert.deepEqual(oldResult, { started: true, current: false, value: 'old result' })
  assert.equal(lock.isCurrent(oldSessionId), false)
  assert.equal(lock.isCurrent(reopenedSessionId), true)
})

test('detail sessions ignore stale success and failure from an earlier open', async () => {
  const moduleUrl = pathToFileURL(
    resolve(pcRoot, 'src/views/project/materialRequisition/materialRequisitionRules.mjs')
  ).href
  const { createDetailSession } = await import(moduleUrl)
  const session = createDetailSession()
  const state = { loading: false, error: '', value: undefined }
  const deferred = () => {
    let resolvePromise
    let rejectPromise
    const promise = new Promise((resolve, reject) => {
      resolvePromise = resolve
      rejectPromise = reject
    })
    return { promise, resolve: resolvePromise, reject: rejectPromise }
  }
  const run = (sessionId, request) =>
    session.run({
      sessionId,
      request,
      onStart: () => {
        state.loading = true
        state.error = ''
      },
      onSuccess: (value) => {
        state.value = value
      },
      onError: () => {
        state.error = '加载失败'
      },
      onFinish: () => {
        state.loading = false
      }
    })

  const first = deferred()
  const second = deferred()
  const firstRun = run(session.start(), () => first.promise)
  const secondRun = run(session.start(), () => second.promise)
  second.resolve({ id: 2 })
  await secondRun
  first.resolve({ id: 1 })
  await firstRun
  assert.deepEqual(state, { loading: false, error: '', value: { id: 2 } })

  const staleFailure = deferred()
  const latest = deferred()
  const staleRun = run(session.start(), () => staleFailure.promise)
  const latestRun = run(session.start(), () => latest.promise)
  staleFailure.reject(new Error('stale'))
  await staleRun
  assert.equal(state.loading, true)
  assert.equal(state.error, '')
  latest.resolve({ id: 3 })
  await latestRun
  assert.deepEqual(state, { loading: false, error: '', value: { id: 3 } })
})

test('confirmation treats only cancel and close as no-op and propagates failures', async () => {
  const moduleUrl = pathToFileURL(
    resolve(pcRoot, 'src/views/project/shared/confirmProjectAction.mjs')
  ).href
  const { confirmProjectAction } = await import(moduleUrl)

  assert.equal(await confirmProjectAction(async () => undefined, '确认提交'), true)
  assert.equal(await confirmProjectAction(async () => Promise.reject('cancel'), '确认提交'), false)
  assert.equal(await confirmProjectAction(async () => Promise.reject('close'), '确认提交'), false)
  const unknownError = new Error('dialog failed')
  await assert.rejects(
    () => confirmProjectAction(async () => Promise.reject(unknownError), '确认提交'),
    (error) => error === unknownError
  )
})

test('material requisition page wires real flows, permissions and persistent failure states', async () => {
  const source = await readPcFile('src/views/project/materialRequisition/index.vue')
  assertTokens(source, [
    "defineOptions({ name: 'ProjectMaterialRequisition' })",
    'ProjectMaterialRequisitionApi.getRequisitionPage',
    'ProjectMaterialRequisitionApi.getRequisition',
    'ProjectMaterialRequisitionApi.getVersionChain',
    'ProjectMaterialRequisitionApi.deleteRequisition',
    'ProjectMaterialRequisitionApi.submitRequisition',
    "v-hasPermi=\"['project:material-requisition:create']\"",
    "v-hasPermi=\"['project:material-requisition:update']\"",
    "v-hasPermi=\"['project:material-requisition:delete']\"",
    'getRequisitionActions',
    'createAtomicActionLock',
    'await actionLock.run',
    'confirmProjectAction',
    'v-if="errorMessage"',
    '@click="getList"',
    'detailErrorMessage',
    'versionErrorMessage',
    ':disabled="actionLoadingId !== undefined"',
    ':loading="actionLoadingId === asLongString(row.id)"',
    '<MaterialRequisitionForm',
    '@success="handleFormSuccess"',
    '<Pagination',
    '@pagination="getList"'
  ])
  assert.match(source, /if \(!confirmed\) \{ lastAction\.value = undefined; return \}[\s\S]*?await ProjectMaterialRequisitionApi\.deleteRequisition/)
  assert.match(source, /if \(!confirmed\) \{ lastAction\.value = undefined; return \}[\s\S]*?await ProjectMaterialRequisitionApi\.submitRequisition/)
  assert.match(source, /onSuccess: \(data: PageResult<ProjectMaterialRequisitionVO\[]>\)/)
  assert.doesNotMatch(source, /catch\s*\([^)]*\)\s*\{\s*\}/)
})

test('material requisition form preserves item validation and atomic saves while removing change', async () => {
  const source = await readPcFile(
    'src/views/project/materialRequisition/MaterialRequisitionForm.vue'
  )
  assertTokens(source, [
    'ProjectMaterialRequisitionApi.createRequisition',
    'ProjectMaterialRequisitionApi.updateRequisition',
    'validateItemValues',
    'onOwnerTypeChange',
    'buildRequisitionItemPayloads',
    'createDetailSession',
    'createAtomicActionLock',
    'formActionLock.startSession',
    'formActionLock.isCurrent',
    ':before-close="beforeClose"',
    'addItem',
    'removeItem',
    'item.materialId',
    'item.qty',
    ':loading="submitLoading"',
    ':disabled="submitLoading"',
    "emit('success')"
  ])
  assert.doesNotMatch(source, /changeRequisition|ProjectMaterialRequisitionChangeReqVO|planApprovalId|item\.unitPrice|referencePrice/)
  assert.match(source, /try\s*\{[\s\S]*?await ProjectMaterialRequisitionApi\.[\s\S]*?\}\s*finally\s*\{[\s\S]*?submitLoading\.value = false/)
  assert.doesNotMatch(source, /Number\(item\.(qty|unitPrice)\)/)
  assert.doesNotMatch(source, /item\.qty\s*===|item\.qty\s*!==/)
  assert.doesNotMatch(source, /catch\s*\([^)]*\)\s*\{\s*\}/)
  const submitStart = source.indexOf('const submitForm = async () => {')
  const submitSource = source.slice(submitStart)
  assert.ok(
    submitSource.indexOf('submitLoading.value = true') < submitSource.indexOf('await formRef.value?.validate()'),
    'submit lock must activate before validation starts'
  )
})

test('material requisition API models DECIMAL fields as strings', async () => {
  const source = await readPcFile('src/api/project/materialRequisition/index.ts')
  assert.match(source, /qty: string/)
  assert.match(source, /unitPrice\?: string/)
  assert.match(source, /amount\?: string/)
  assert.doesNotMatch(source, /qty: number \| string|unitPrice\?: number \| string/)
  assert.match(
    source,
    /export interface ProjectMaterialRequisitionUpdateReqVO[\s\S]*?extends ProjectMaterialRequisitionSaveReqVO[\s\S]*?id: string/
  )
  assert.match(source, /updateRequisition: async \(data: ProjectMaterialRequisitionUpdateReqVO\)/)
})
