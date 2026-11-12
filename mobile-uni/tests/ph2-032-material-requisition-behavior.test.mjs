import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import test from 'node:test'
import ts from 'typescript'
import * as vue from 'vue'
import { compileScript, parse } from '@vue/compiler-sfc'

const root = resolve(dirname(fileURLToPath(import.meta.url)), '../src')
const ID = '9007199254740993', WAREHOUSE = '9007199254740994', BATCH = '9007199254740995'
const tick = async () => { await new Promise(setImmediate); await vue.nextTick() }
const pending = () => { let resolve, reject; const promise = new Promise((yes, no) => { resolve = yes; reject = no }); return { promise, resolve, reject } }
function loader(mocks = {}, inlineTemplate = false) {
  const cache = new Map()
  const load = (path) => {
    const file = resolve(root, path)
    assert.ok(existsSync(file), `PH2-032尚未实现：${path}`)
    if (cache.has(file)) return cache.get(file)
    let source = readFileSync(file, 'utf8')
    if (file.endsWith('.vue')) source = compileScript(parse(source).descriptor, { id: 'ph2-032-uni', inlineTemplate, templateOptions: { compilerOptions: { isCustomElement: tag => ['view', 'text', 'input', 'textarea', 'label', 'button'].includes(tag) } } }).content
    const exports = {}; cache.set(file, exports)
    const require = name => {
      if (name in mocks) return mocks[name]
      if (name === 'vue') return vue
      if (name.startsWith('@/')) return load(name.slice(2) + (name.endsWith('.vue') ? '' : '.ts'))
      if (name.startsWith('.')) return load(resolve(dirname(file), name) + (name.endsWith('.vue') ? '' : '.ts'))
      throw new Error(`未提供测试依赖：${name}`)
    }
    new Function('exports', 'require', ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020 } }).outputText)(exports, require)
    return exports
  }
  return load
}
const placeholder = { default: vue.defineComponent({ setup: () => () => vue.h('placeholder') }) }
function pageFixture(path, api = {}, inline = false, outbound = {}) {
  let onLoad = () => {}, onShow = () => {}, onUnload = () => {}
  const saved = [], calls = [], toasts = []
  const mocks = {
    '@/api/applications': { getMaterialOptions: async () => [{ id: '20', label: '钢板' }],
      createMaterialApplication: async data => { saved.push(data); return ID }, updateMaterialApplication: async (id, data) => { saved.push({ id, ...data }); return true },
      purchaseLineAmount: () => '25.00', isGeneralPlanProcessConfigured: async () => true, ...api },
    '@/api/materialRequisitionOutbound': undefined,
    '@/platform/request': { request: async options => { calls.push(options); return outbound.result ?? result() } },
    '@/api/warehouse': { getMaterialWarehouseOptions: async () => [{ id: WAREHOUSE, code: 'W', name: '物料库', status: 0 }],
      getMaterialWarehouseStock: async () => ({ availableStock: '10.0000', unit: '张' }), warehouseFailure: reason => reason.message },
    '@/api/projectProcess': { getProjectOptions: async () => [{ id: ID, name: '项目甲' }] },
    '@/platform/pageAccess': { requireSession: async () => true },
    '@/platform/permissions': { decidePermission: () => 'allowed' },
    '@/stores/auth': { authState: vue.reactive({ ready: true, permissions: ['*:*:*'] }), refreshAuth: async () => {} },
    '@/platform/navigation': { navigateBack: async () => {}, navigateTo: async () => {} },
    '@dcloudio/uni-app': { onLoad: cb => { onLoad = cb }, onShow: cb => { onShow = cb }, onUnload: cb => { onUnload = cb } }
  }
  delete mocks['@/api/materialRequisitionOutbound']
  if (outbound.api) mocks['@/api/materialRequisitionOutbound'] = outbound.api
  for (const name of ['BusinessDatePicker', 'AttachmentEditor', 'BusinessPicker', 'BusinessPager', 'BusinessState', 'CustomFieldsEditor', 'PageHeader', 'FloatingAction']) mocks[`@/components/${name}.vue`] = placeholder
  globalThis.uni = { showToast: value => toasts.push(value) }
  const component = loader(mocks, inline)(path).default
  const scope = vue.effectScope()
  const page = inline ? undefined : scope.run(() => component.setup({}, { expose: () => {} }))
  return { component, page, saved, calls, toasts, loadPage: query => onLoad(query), showPage: () => onShow(), dispose: () => { onUnload(); scope.stop() } }
}
const summary = (status = 'POSTED') => ({ resultStatus: status, outboundTime: status === 'POSTED' ? '2026-11-02T10:30:00' : null,
  costDate: status === 'POSTED' ? '2026-11-02' : null, originalBookingAmount: status === 'POSTED' ? '12.35' : null, effectiveAmount: status === 'POSTED' ? '0.00' : null })
const result = (status = 'POSTED') => ({ requisitionId: ID, requisitionNo: 'LL-032', ownerType: 'COMPANY', projectId: null, projectName: null, summary: summary(status),
  warehouses: status !== 'POSTED' ? [] : [{ warehouseId: WAREHOUSE, warehouseCode: 'W-1', warehouseName: '物料库', originalAmount: '12.345679900875', effectiveAmount: '0.000000000000', items: [
    { requisitionItemId: '40', materialId: '20', materialCode: 'M-1', materialName: '钢板', specModel: 'A', unit: '张', qty: '1.2345', allocations: [
      { batchId: BATCH, stockLedgerId: '50', qty: '1.2345', consumedUnitPrice: '10.00055075', consumedAmount: '12.345679900875', consumedPriceVersion: 0,
        effectiveUnitPrice: '0.00000000', effectiveAmount: '0.000000000000', effectivePriceVersion: 1, inboundTime: '2026-10-01T00:00:00', sourceType: 'stock_initialization' }
    ] }
  ] }] })
const detail = (overrides = {}) => ({ id: ID, kind: 'material', number: 'LL-032', ownerType: 'COMPANY', projectId: undefined, status: 'confirmed', approvalStatus: 'APPROVED',
  amount: '99999.99', outboundSummary: summary(), availableActions: ['CHANGE'], planApprovalId: '987654321000000000', planApprovalNo: 'JH-HISTORY',
  items: [{ id: '40', materialId: '20', warehouseId: WAREHOUSE, warehouseName: '物料库', materialName: '钢板', qty: '1.2345', unitPrice: '99999.99', amount: '99999.99' }], ...overrides })
const validForm = page => Object.assign(page.form, { ownerType: 'PROJECT', projectId: ID, requisitionNo: 'LL-032', materialItems: [{ materialId: '20', warehouseId: WAREHOUSE, qty: '1.2345', remark: '' }] })

test('真实领料表单必须选择归属和有效项目；切公司清项目且保存不带计划或报价', async () => {
  const f = pageFixture('pages/applications/form.vue'); f.loadPage({ kind: 'material' }); await tick(); validForm(f.page)
  f.page.form.ownerType = ''; await f.page.save(); assert.equal(f.saved.length, 0); assert.match(f.page.error.value, /归属/)
  f.page.form.ownerType = 'PROJECT'; f.page.form.projectId = '999'; await f.page.save(); assert.equal(f.saved.length, 0); assert.match(f.page.error.value, /项目/)
  f.page.form.projectId = ID; f.page.form.ownerType = 'COMPANY'; await tick(); assert.equal(f.page.form.projectId, '')
  Object.assign(f.page.form, { projectId: ID, planApprovalId: '7', amount: '99' })
  Object.assign(f.page.form.materialItems[0], { unitPrice: '8', amount: '9' })
  await f.page.save(); assert.equal(f.saved.length, 1); assert.equal(f.saved[0].ownerType, 'COMPANY')
  assert.equal(f.saved[0].projectId, undefined); assert.equal(f.saved[0].planApprovalId, undefined); assert.equal(f.saved[0].amount, undefined)
  assert.deepEqual(f.saved[0].items[0], { materialId: '20', warehouseId: WAREHOUSE, qty: '1.2345', remark: undefined }); f.dispose()
})

test('真实项目领料保存保留长ID和数量字符串，历史公司草稿回显归属且已出库不可编辑', async () => {
  const f = pageFixture('pages/applications/form.vue'); f.loadPage({ kind: 'material' }); await tick(); validForm(f.page); await f.page.save()
  assert.equal(f.saved[0].ownerType, 'PROJECT'); assert.equal(f.saved[0].projectId, ID); assert.equal(f.saved[0].items[0].qty, '1.2345'); f.dispose()
  const edit = pageFixture('pages/applications/form.vue', { getApplicationDetail: async () => detail({ status: 'draft', outboundSummary: summary('NOT_POSTED'), availableActions: ['EDIT'] }) })
  edit.loadPage({ kind: 'material', id: ID }); await tick(); assert.equal(edit.page.form.ownerType, 'COMPANY'); assert.equal(edit.page.form.projectId, ''); edit.dispose()
  const posted = pageFixture('pages/applications/form.vue', { getApplicationDetail: async () => detail({ availableActions: ['EDIT', 'CHANGE'] }) })
  posted.loadPage({ kind: 'material', id: ID }); await tick(); assert.equal(posted.page.ready.value, false); assert.match(posted.page.error.value, /不允许编辑|只读/); posted.dispose()
})

test('真实申请API材料保存白名单净化，列表详情保留归属和精确summary而不重算quote', async () => {
  const calls = [], raw = detail()
  const api = loader({ '@/platform/request': { request: async options => { calls.push(options); return options.url.endsWith('/page') ? { list: [raw], total: 1 } : raw } } })('api/applications.ts')
  await api.createMaterialApplication({ ownerType: 'COMPANY', projectId: ID, requisitionNo: 'LL', planApprovalId: '1', amount: '99', items: [{ materialId: '20', warehouseId: WAREHOUSE, qty: '1.2345', unitPrice: '99', amount: '99' }] })
  assert.equal(calls[0].data.projectId, undefined); assert.equal(calls[0].data.planApprovalId, undefined); assert.equal(calls[0].data.amount, undefined)
  assert.equal(calls[0].data.items[0].unitPrice, undefined); assert.equal(calls[0].data.items[0].amount, undefined)
  const list = await api.getApplicationPage('material', {}), loaded = await api.getApplicationDetail('material', ID)
  assert.equal(list.list[0].ownerType, 'COMPANY'); assert.equal(list.list[0].outboundSummary.effectiveAmount, '0.00')
  assert.equal(loaded.id, ID); assert.equal(loaded.outboundSummary.originalBookingAmount, '12.35')
})

test('真实本人出库API仅GET原单ID，长ID及decimal原样，拒绝不安全编号/错单和原始异常', async () => {
  let raw = result(), failure, calls = []
  const api = loader({ '@/platform/request': { request: async options => { calls.push(options); if (failure) throw failure; return raw } } })('api/materialRequisitionOutbound.ts')
  const value = await api.getMaterialRequisitionOutbound(ID)
  assert.equal(calls[0].url, '/project/mobile/material-requisition/outbound'); assert.equal(calls[0].method || 'GET', 'GET'); assert.deepEqual(calls[0].query, { id: ID })
  assert.equal(value.warehouses[0].warehouseId, WAREHOUSE); assert.equal(value.warehouses[0].items[0].allocations[0].batchId, BATCH)
  assert.equal(value.warehouses[0].items[0].allocations[0].consumedAmount, '12.345679900875')
  raw = { ...result(), requisitionId: '21' }; await assert.rejects(api.getMaterialRequisitionOutbound(ID), /领料出库查询.*不匹配/)
  raw = result(); raw.warehouses[0].warehouseId = Number(WAREHOUSE); await assert.rejects(api.getMaterialRequisitionOutbound(ID), /领料出库查询.*编号/)
  raw = result(); raw.warehouses[0].items[0].allocations[0].effectiveAmount = 0.123456789012345; await assert.rejects(api.getMaterialRequisitionOutbound(ID), /领料出库查询.*金额|领料出库查询.*数值/)
  failure = new Error('SQLException\nstack secret'); await assert.rejects(api.getMaterialRequisitionOutbound(ID), error => /领料出库查询/.test(error.message) && !/SQL|stack|secret/.test(error.message))
})

const textContent = node => (node.text || '') + node.children.map(textContent).join('')
function mountHost(component, props = {}) {
  const make = (type, text = '') => ({ type, text, props: {}, children: [], parent: null })
  const renderer = vue.createRenderer({ createElement: type => make(type), createText: text => make('#text', text), createComment: () => make('#comment'),
    insert(node, parent, anchor = null) { if (node.parent) this.remove(node); node.parent = parent; const at = parent.children.indexOf(anchor); parent.children.splice(at < 0 ? parent.children.length : at, 0, node) },
    remove(node) { if (node.parent) node.parent.children.splice(node.parent.children.indexOf(node), 1); node.parent = null }, setText(node, text) { node.text = text },
    setElementText(node, text) { node.text = text; node.children = [] }, patchProp(node, key, _old, value) { node.props[key] = value }, parentNode: node => node.parent,
    nextSibling: node => node.parent?.children[node.parent.children.indexOf(node) + 1] || null })
  const host = make('root'), app = renderer.createApp(component, props); app.mount(host); return { host, app }
}

test('真实详情模板仅显示FIFO原快照/现有效成本、实际日期、历史计划；不把quote或内部ID展示为业务值', async () => {
  const f = pageFixture('pages/applications/detail.vue', { getApplicationDetail: async () => detail() }, true)
  const { host, app } = mountHost(f.component)
  try {
    f.loadPage({ kind: 'material', id: ID }); await tick(); const text = textContent(host)
    assert.match(text, /公司领料/); assert.match(text, /有效成本/); assert.match(text, /0\.00 元/); assert.match(text, /原入账金额/); assert.match(text, /12\.35/)
    assert.match(text, /原耗用单价/); assert.match(text, /10\.00055075/); assert.match(text, /现有效单价/); assert.match(text, /0\.00000000/)
    assert.match(text, /12\.345679900875/); assert.match(text, /2026-11-02/); assert.match(text, /2026-10-01/); assert.match(text, /初始库存/)
    assert.match(text, /历史关联计划/); assert.match(text, /JH-HISTORY/)
    assert.doesNotMatch(text, /99999|900719925474099|987654321000000000|行金额 25|变更|确认出库/)
  } finally { f.dispose(); app.unmount() }
})

test('真实列表按summary区分未出库、历史无FIFO、有效零元；采购仍待定价', async () => {
  const f = pageFixture('pages/applications/index.vue')
  assert.match(f.page.applicationSummary(detail()), /0\.00 元/)
  assert.match(f.page.applicationSummary(detail({ outboundSummary: summary('NOT_POSTED') })), /未出库/)
  assert.match(f.page.applicationSummary(detail({ outboundSummary: summary('LEGACY_NO_FIFO') })), /历史.*无.*FIFO/)
  assert.doesNotMatch(f.page.applicationSummary(detail({ outboundSummary: summary('LEGACY_NO_FIFO') })), /99999|0\.00/)
  assert.equal(f.page.applicationSummary({ kind: 'purchase' }), '待采购定价'); f.dispose()
})

test('真实出库组件历史和未出库不伪造金额、日期及确认入口', () => {
  const component = loader({ '@/platform/request': { request: () => assert.fail('只读展示组件不发请求') } }, true)('pages/applications/MaterialRequisitionOutbound.vue').default
  for (const status of ['NOT_POSTED', 'LEGACY_NO_FIFO']) {
    const { host, app } = mountHost(component, { result: result(status) })
    try { assert.match(textContent(host), status === 'NOT_POSTED' ? /未出库/ : /历史.*无.*FIFO/); assert.doesNotMatch(textContent(host), /0\.00|2026-|确认出库|提交审批/) } finally { app.unmount() }
  }
})

test('真实详情失败先清旧单结果；切单和离页后晚响应不能回填', async () => {
  const reads = [], queries = []
  const f = pageFixture('pages/applications/detail.vue', { getApplicationDetail: async (_kind, id) => detail({ id, number: `LL-${id}` }) }, false,
    { api: { getMaterialRequisitionOutbound: id => { const request = pending(); queries.push(id); reads.push(request); return request.promise }, materialOutboundFailure: () => '领料出库查询失败：网络失败' } })
  f.loadPage({ kind: 'material', id: ID }); await tick(); assert.equal(reads.length, 1, '领料详情必须查询本人出库事实'); reads[0].resolve(result()); await tick()
  assert.equal(f.page.outbound.value.requisitionId, ID)
  const retry = f.page.load(); await tick(); assert.equal(f.page.outbound.value, undefined); reads[1].reject(new Error('network')); await retry
  assert.equal(f.page.outbound.value, undefined); assert.match(f.page.error.value, /领料出库/)
  f.loadPage({ kind: 'material', id: ID }); await tick(); f.loadPage({ kind: 'material', id: '21' }); await tick()
  reads[3].resolve({ ...result(), requisitionId: '21' }); await tick(); reads[2].resolve(result()); await tick()
  assert.equal(f.page.detail.value.id, '21'); assert.equal(f.page.outbound.value.requisitionId, '21')
  const last = f.page.load(); await tick(); f.dispose(); reads[4].resolve({ ...result(), requisitionId: '21' }); await last
  assert.equal(f.page.outbound.value, undefined); assert.equal(queries.length, 5)
})

test('真实列表切分类晚响应不能覆盖新分类；失败清空旧记录', async () => {
  const reads = []
  const f = pageFixture('pages/applications/index.vue', { getApplicationPage: kind => { const request = pending(); reads.push({ kind, ...request }); return request.promise } })
  f.loadPage({ kind: 'material' }); const old = f.page.load(); await tick(); f.page.switchKind('purchase'); await tick()
  reads[1].resolve({ list: [{ id: '21', kind: 'purchase' }], total: 1 }); await tick(); reads[0].resolve({ list: [detail()], total: 1 }); await old
  assert.equal(f.page.rows.value[0].kind, 'purchase'); assert.equal(f.page.kind.value, 'purchase')
  const retry = f.page.load(); await tick(); reads[2].reject(new Error('申请列表读取：网络失败')); await retry
  assert.deepEqual(f.page.rows.value, []); assert.equal(f.page.total.value, 0); f.dispose()
})

test('真实领料编辑切单及离页隔离晚响应，读取失败后不能保存旧草稿', async () => {
  const reads = []
  const f = pageFixture('pages/applications/form.vue', { getApplicationDetail: (_kind, id) => { const request = pending(); reads.push({ id, ...request }); return request.promise } })
  f.loadPage({ kind: 'material', id: ID }); await tick(); f.loadPage({ kind: 'material', id: '21' }); await tick()
  reads[1].resolve(detail({ id: '21', number: 'LL-NEW', status: 'draft', outboundSummary: summary('NOT_POSTED'), availableActions: ['EDIT'] })); await tick()
  reads[0].resolve(detail({ number: 'LL-OLD', status: 'draft', outboundSummary: summary('NOT_POSTED'), availableActions: ['EDIT'] })); await tick()
  assert.equal(f.page.form.requisitionNo, 'LL-NEW')
  const retry = f.page.load(); await tick(); reads[2].reject(new Error('领料申请读取：网络失败')); await retry
  assert.equal(f.page.ready.value, false); await f.page.save(); assert.equal(f.saved.length, 0)
  const last = f.page.load(); await tick(); f.dispose(); reads[3].resolve(detail({ status: 'draft', outboundSummary: summary('NOT_POSTED'), availableActions: ['EDIT'] })); await last
  assert.equal(f.page.ready.value, false)
})

test('费用、普通计划与采购保存保留各自项目、数量和价格合同', async () => {
  for (const kind of ['cost', 'plan', 'purchase']) {
    const saved = [], f = pageFixture('pages/applications/form.vue', { createCostApplication: async data => { saved.push(data); return ID }, createPlanApplication: async data => { saved.push(data); return ID } })
    f.loadPage({ kind }); await tick()
    Object.assign(f.page.form, { ownerType: 'COMPANY', applyNo: 'FY', costType: '材料', amount: '12.34', planNo: 'JH', planType: kind === 'purchase' ? 'purchase' : 'expense', purchaseItems: [{ ownerType: 'COMPANY', projectId: '', materialId: '20', qty: '2', unitPrice: '9' }] })
    if (kind !== 'purchase') { await f.page.save(); assert.equal(saved.length, 0); assert.match(f.page.error.value, /项目/); f.page.form.projectId = ID }
    await f.page.save(); assert.equal(saved.length, 1)
    if (kind === 'purchase') { assert.equal(saved[0].amount, undefined); assert.equal(saved[0].purchaseItems[0].unitPrice, undefined); assert.equal(saved[0].purchaseItems[0].qty, '2') }
    else { assert.equal(saved[0].projectId, ID); assert.equal(saved[0].amount, '12.34') }
    f.dispose()
  }
})
