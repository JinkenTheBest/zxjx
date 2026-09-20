import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import { dirname, resolve } from 'node:path'
import test from 'node:test'
import { fileURLToPath, pathToFileURL } from 'node:url'

const projectRoot = resolve(dirname(fileURLToPath(import.meta.url)), '../../../..')
const pcRoot = resolve(projectRoot, 'yudao-ui/yudao-ui-admin-vue3')

const readProjectFile = (relativePath) => readFile(resolve(projectRoot, relativePath), 'utf8')
const readPcFile = (relativePath) => readFile(resolve(pcRoot, relativePath), 'utf8')
const importPcFile = (relativePath) => import(pathToFileURL(resolve(pcRoot, relativePath)).href)

const assertTokens = (source, tokens) => {
  for (const token of tokens) {
    assert.ok(source.includes(token), `missing token: ${token}`)
  }
}

test('seed routes resolve to the bounded outbound and delivery signoff pages', async () => {
  const seed = await readProjectFile('db/seed.sql')

  for (const component of ['project/productOutbound/index', 'project/deliverySignoff/index']) {
    assert.ok(seed.includes(`'${component}'`), `missing menu component ${component}`)
  }
})

test('fulfillment APIs use exact backend contracts and never send operator identity', async () => {
  const outboundApi = await readPcFile('src/api/project/productOutbound/index.ts')
  const signoffApi = await readPcFile('src/api/project/deliverySignoff/index.ts')

  assertTokens(outboundApi, [
    'ProjectProductOutboundPageReqVO extends PageParam',
    'ProjectProductOutboundSaveItemVO',
    'ProjectProductOutboundRespItemVO extends ProjectProductOutboundSaveItemVO',
    'ProjectProductOutboundSaveReqVO',
    'ProjectProductOutboundVO',
    "url: '/project/product-outbound/page', params",
    "url: '/project/product-outbound/get', params: { id }",
    "url: '/project/product-outbound/create', data",
    "url: '/project/product-outbound/update', data",
    "url: '/project/product-outbound/delete', params: { id }",
    "url: '/project/product-outbound/confirm', params: { id }",
    "url: '/project/product-outbound/reverse', params: { id, reason }"
  ])
  assert.match(outboundApi, /deleteOutbound:[\s\S]*?request\.delete/)
  assert.match(outboundApi, /confirmOutbound:[\s\S]*?request\.post/)
  assert.match(outboundApi, /reverseOutbound:[\s\S]*?request\.post/)
  assert.match(
    outboundApi,
    /request\.get<PageResult<ProjectProductOutboundVO\[\]>>\(\{\s*url: '\/project\/product-outbound\/page', params/
  )
  assert.match(
    outboundApi,
    /interface ProjectProductOutboundSaveItemVO[\s\S]*?qty: string[\s\S]*?unitPrice\?: string/
  )
  assert.match(
    outboundApi,
    /interface ProjectProductOutboundRespItemVO[\s\S]*?amount\?: string/
  )

  assertTokens(signoffApi, [
    'ProjectDeliverySignoffPageReqVO extends PageParam',
    'ProjectDeliverySignoffSaveReqVO',
    'ProjectDeliverySignoffVO',
    "url: '/project/delivery-signoff/page', params",
    "url: '/project/delivery-signoff/get', params: { id }",
    "url: '/project/delivery-signoff/create', data"
  ])
  assert.match(signoffApi, /createSignoff:[\s\S]*?request\.post/)
  assert.match(
    signoffApi,
    /request\.get<PageResult<ProjectDeliverySignoffVO\[\]>>\(\{\s*url: '\/project\/delivery-signoff\/page', params/
  )
  assert.doesNotMatch(`${outboundApi}\n${signoffApi}`, /operator(User)?Id|loginUserId/)
})

test('outbound dangerous actions cancel safely, require a trimmed reason and propagate failures', async () => {
  const {
    assertSafeEditableOutbound,
    buildOutboundSavePayload,
    confirmOutboundThenRefresh,
    normalizeReverseReason,
    reverseOutboundThenRefresh
  } =
    await importPcFile('src/views/project/productOutbound/outboundActions.mjs')

  const events = []
  const cancelled = await confirmOutboundThenRefresh({
    confirm: async () => {
      throw 'cancel'
    },
    request: async () => events.push('request'),
    refresh: async () => events.push('refresh')
  })
  assert.equal(cancelled, false)
  assert.deepEqual(events, [])

  assert.equal(normalizeReverseReason('  运输单录入错误  '), '运输单录入错误')
  assert.throws(() => normalizeReverseReason('   '), /冲销原因不能为空/)

  const requestError = new Error('stock write failed')
  await assert.rejects(
    confirmOutboundThenRefresh({
      confirm: async () => undefined,
      request: async () => {
        throw requestError
      },
      refresh: async () => events.push('unexpected refresh')
    }),
    requestError
  )
  assert.doesNotMatch(events.join(','), /unexpected/)

  let receivedReason = ''
  const reversed = await reverseOutboundThenRefresh({
    reason: '  客户要求更正  ',
    confirm: async () => undefined,
    request: async (reason) => {
      receivedReason = reason
    },
    refresh: async () => events.push('reverse refreshed')
  })
  assert.equal(reversed, true)
  assert.equal(receivedReason, '客户要求更正')
  assert.equal(events.at(-1), 'reverse refreshed')

  assert.throws(
    () => assertSafeEditableOutbound({ warehouseCode: 'A01' }),
    /后端详情缺少仓库字段，无法安全编辑/
  )
  assert.throws(
    () => assertSafeEditableOutbound({ warehouseName: '成品仓' }),
    /后端详情缺少仓库字段，无法安全编辑/
  )
  assert.doesNotThrow(() =>
    assertSafeEditableOutbound({ warehouseCode: 'A01', warehouseName: '成品仓' })
  )

  const payload = buildOutboundSavePayload({
    id: 9,
    outboundNo: ' CK-9 ',
    projectId: 100,
    customerName: ' 客户 ',
    outboundDate: '2026-07-22',
    vehicleNo: ' 沪A ',
    warehouseCode: ' A01 ',
    warehouseName: ' 成品仓 ',
    remark: ' 备注 ',
    items: [
      {
        id: 10,
        outboundId: 9,
        materialId: 200,
        productName: ' 产品 ',
        specModel: ' 规格 ',
        unit: ' 件 ',
        qty: '9007199254740993.0000',
        unitPrice: '3.20',
        amount: '28823037615171177.60',
        remark: ' 明细 '
      }
    ]
  })
  assert.deepEqual(Object.keys(payload.items[0]).sort(), [
    'id',
    'materialId',
    'productName',
    'qty',
    'remark',
    'specModel',
    'unit',
    'unitPrice'
  ])
  assert.equal(payload.items[0].productName, '产品')
  assert.equal(payload.items[0].qty, '9007199254740993.0000')
  assert.equal('outboundId' in payload.items[0], false)
  assert.equal('amount' in payload.items[0], false)
})

test('outbound quantities use exact feature-local decimals and reject invalid precision', async () => {
  const { quantitiesEqual, quantityExceeds, toScaledQuantity } = await importPcFile(
    'src/views/project/productOutbound/quantity.mjs'
  )

  assert.equal(quantitiesEqual('0.1000', '0.1'), true)
  assert.equal(quantityExceeds('10.0001', '10.0000'), true)
  assert.equal(quantityExceeds('9007199254740993.0000', '9007199254740992.0000'), true)
  assert.equal(toScaledQuantity('9007199254740993.0000'), 90071992547409930000n)
  assert.throws(() => toScaledQuantity(9007199254740993), /大数必须使用十进制字符串/)
  assert.throws(() => toScaledQuantity('1.00001'), /最多 4 位小数/)
  assert.throws(() => toScaledQuantity('1e3'), /有效数量/)
  assert.throws(() => toScaledQuantity('NaN'), /有效数量/)
})

test('form submit locks are acquired before validation and ignore rapid duplicate submits', async () => {
  for (const relativePath of [
    'src/views/project/productOutbound/outboundActions.mjs',
    'src/views/project/deliverySignoff/signoffActions.mjs'
  ]) {
    const { createSubmitLock } = await importPcFile(relativePath)
    const submitOnce = createSubmitLock()
    let releaseRequest
    const requestGate = new Promise((resolvePromise) => {
      releaseRequest = resolvePromise
    })
    let requestCount = 0
    const operation = async () => {
      requestCount += 1
      await requestGate
    }

    const first = submitOnce(operation)
    const second = submitOnce(operation)
    assert.equal(await second, false)
    assert.equal(requestCount, 1)
    releaseRequest()
    assert.equal(await first, true)
  }
})

test('outbound edit sessions ignore stale success, failure and finally callbacks', async () => {
  const helperSource = await readPcFile(
    'src/views/project/productOutbound/outboundActions.mjs'
  )
  assert.match(helperSource, /\{ request, onSuccess, onError = undefined, onFinally \}/)

  const { createOpenSession } = await importPcFile(
    'src/views/project/productOutbound/outboundActions.mjs'
  )
  const openSession = createOpenSession()
  const state = { value: undefined, error: '', loading: false, visible: false }

  const createDeferred = () => {
    let resolvePromise
    let rejectPromise
    const promise = new Promise((resolve, reject) => {
      resolvePromise = resolve
      rejectPromise = reject
    })
    return { promise, resolve: resolvePromise, reject: rejectPromise }
  }
  const runEdit = (deferred) => {
    const sessionId = openSession.begin()
    state.loading = true
    state.error = ''
    state.visible = false
    const result = openSession.run(sessionId, {
      request: () => deferred.promise,
      onSuccess: (value) => {
        state.value = value
        state.visible = true
      },
      onError: (error) => {
        state.error = error.message
      },
      onFinally: () => {
        state.loading = false
      }
    })
    return result
  }

  const editA = createDeferred()
  const editB = createDeferred()
  const editARun = runEdit(editA)
  const editBRun = runEdit(editB)
  editB.resolve('B')
  assert.equal(await editBRun, true)
  assert.deepEqual(state, { value: 'B', error: '', loading: false, visible: true })
  editA.resolve('A')
  assert.equal(await editARun, false)
  assert.deepEqual(state, { value: 'B', error: '', loading: false, visible: true })

  const staleFailure = createDeferred()
  const staleRun = runEdit(staleFailure)
  openSession.begin()
  Object.assign(state, { value: 'create', error: '', loading: false, visible: true })
  staleFailure.reject(new Error('old failure'))
  assert.equal(await staleRun, false)
  assert.deepEqual(state, { value: 'create', error: '', loading: false, visible: true })

  const activeFailure = new Error('active failure')
  const activeSessionId = openSession.begin()
  let activeFinallyCount = 0
  await assert.rejects(
    openSession.run(activeSessionId, {
      request: async () => {
        throw activeFailure
      },
      onSuccess: () => assert.fail('active failure must not call success'),
      onFinally: () => {
        activeFinallyCount += 1
      }
    }),
    activeFailure
  )
  assert.equal(activeFinallyCount, 1)
})

test('signoff confirmation cancellation is a no-op and request failures stay visible', async () => {
  const { createSignoffThenRefresh } = await importPcFile(
    'src/views/project/deliverySignoff/signoffActions.mjs'
  )
  const events = []

  const cancelled = await createSignoffThenRefresh({
    confirm: async () => {
      throw 'close'
    },
    request: async () => events.push('request'),
    refresh: async () => events.push('refresh')
  })
  assert.equal(cancelled, false)
  assert.deepEqual(events, [])

  const requestError = new Error('signoff failed')
  await assert.rejects(
    createSignoffThenRefresh({
      confirm: async () => undefined,
      request: async () => {
        throw requestError
      },
      refresh: async () => events.push('unexpected refresh')
    }),
    requestError
  )
  assert.deepEqual(events, [])
})

test('outbound page wires status-bound actions, consequences, permissions and persistent recovery', async () => {
  const page = await readPcFile('src/views/project/productOutbound/index.vue')
  const form = await readPcFile('src/views/project/productOutbound/ProductOutboundForm.vue')

  assertTokens(page, [
    "defineOptions({ name: 'ProjectProductOutbound' })",
    'createLatestRequest',
    'ProjectProductOutboundApi.getOutboundPage',
    'ProjectProductOutboundApi.getOutbound',
    'ProjectProductOutboundApi.deleteOutbound',
    'ProjectProductOutboundApi.confirmOutbound',
    'ProjectProductOutboundApi.reverseOutbound',
    'onSuccess: (data: PageResult<ProjectProductOutboundVO[]>)',
    'row.status === \'draft\'',
    'row.status === \'confirmed\'',
    "v-hasPermi=\"['project:product-outbound:create']\"",
    "v-hasPermi=\"['project:product-outbound:update']\"",
    "v-hasPermi=\"['project:product-outbound:delete']\"",
    '确认出库后将扣减库存，并生成不可变库存流水',
    'reverseReason.value.trim()',
    'v-if="errorMessage"',
    '@click="getList"',
    ':disabled="actionLoading"',
    '<Pagination'
  ])
  assertTokens(form, [
    'ProjectProductOutboundApi.createOutbound',
    'ProjectProductOutboundApi.updateOutbound',
    "from './quantity.mjs'",
    'quantitiesEqual',
    'quantityExceeds',
    'assertSafeEditableOutbound(outbound)',
    'buildOutboundSavePayload(formData)',
    'const submitOnce = createSubmitLock()',
    'await submitOnce(async () => {',
    'const openSession = createOpenSession()',
    'const sessionId = openSession.begin()',
    'await openSession.run(sessionId, {',
    'if (!openSession.isCurrent(sessionId)) return',
    'outboundNo',
    'projectId',
    'outboundDate',
    'warehouseCode',
    'items',
    ':loading="formLoading"'
  ])
  assert.doesNotMatch(form, /project\/shared\/quantity\.mjs/)
  assert.match(
    form,
    /const open = async[\s\S]*?dialogVisible\.value = false[\s\S]*?assertSafeEditableOutbound\(outbound\)[\s\S]*?dialogVisible\.value = true/
  )
  assert.match(form, /onSuccess: \(outbound[\s\S]*?assertSafeEditableOutbound\(outbound\)/)
})

test('signoff page validates the backend VO and explains the warranty consequence', async () => {
  const page = await readPcFile('src/views/project/deliverySignoff/index.vue')
  const form = await readPcFile('src/views/project/deliverySignoff/DeliverySignoffForm.vue')

  assertTokens(page, [
    "defineOptions({ name: 'ProjectDeliverySignoff' })",
    'createLatestRequest',
    'ProjectDeliverySignoffApi.getSignoffPage',
    'ProjectDeliverySignoffApi.getSignoff',
    'onSuccess: (data: PageResult<ProjectDeliverySignoffVO[]>)',
    "v-hasPermi=\"['project:delivery-signoff:create']\"",
    'v-if="errorMessage"',
    '@click="getList"',
    '<Pagination'
  ])
  assertTokens(form, [
    'ProjectDeliverySignoffApi.createSignoff',
    'signoffNo',
    'projectId',
    'outboundId',
    'signoffDate',
    'attachmentUrls',
    '客户签收后将进入质保流程',
    'const submitOnce = createSubmitLock()',
    'await submitOnce(async () => {',
    ':loading="formLoading"',
    ':disabled="formLoading"'
  ])
  assert.doesNotMatch(form, /operator(User)?Id|loginUserId/)
})
