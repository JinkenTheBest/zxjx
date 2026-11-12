import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import test from 'node:test'
import ts from 'typescript'
import * as vue from 'vue'
import { compileScript, parse } from '@vue/compiler-sfc'

const root = resolve(dirname(fileURLToPath(import.meta.url)), '../src')
const A = '9007199254740993', B = '9007199254740994'
const options = [{ id: A, code: 'A', name: '物料库', status: 0 }, { id: B, code: 'B', name: '成品库', status: 0 }]
const stock = (warehouseId = A, materialId = '20', availableStock = '8.1250') => ({ warehouseId, materialId, warehouseCode: warehouseId === A ? 'A' : 'B', warehouseName: '物料库', materialName: '钢板', unit: '张', currentStock: '10.0000', availableStock })
const tick = async () => { await new Promise(setImmediate); await vue.nextTick() }
function loader(mocks = {}, inlineTemplate = false) {
  const cache = new Map()
  const load = (path) => {
    const file = resolve(root, path)
    assert.ok(existsSync(file), `PH2-030待实现：${path}`)
    if (cache.has(file)) return cache.get(file)
    let source = readFileSync(file, 'utf8')
    if (file.endsWith('.vue')) source = compileScript(parse(source).descriptor, { id: 'ph2-030-mobile', inlineTemplate, templateOptions: { compilerOptions: { isCustomElement: (tag) => ['view', 'text', 'input', 'textarea', 'label', 'button'].includes(tag) } } }).content
    const exports = {}; cache.set(file, exports)
    const require = (name) => {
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
function fixture(overrides = {}) {
  const rows = vue.ref([{ materialId: '20', warehouseId: A, qty: '1', remark: '' }]), allowed = vue.ref(true)
  const calls = [], api = {
    getMaterialWarehouseOptions: async () => options,
    getMaterialWarehouseStock: async (warehouseId, materialId) => { calls.push([warehouseId, materialId]); return stock(warehouseId, materialId) },
    warehouseFailure: (reason, node) => `${node}：${reason.message || '请求失败'}`, ...overrides
  }
  const load = loader({ '@/api/warehouse': api })
  const state = load('pages/applications/useMaterialWarehouses.ts').useMaterialWarehouses(() => rows.value, () => allowed.value)
  return { rows, allowed, calls, api, state }
}

test('加载真实选项但不自动选仓；每行独立查询且不合并同物料', async () => {
  const f = fixture(); f.rows.value = [{ materialId: '20', warehouseId: '', qty: '1' }]
  await f.state.loadWarehouses(); await tick()
  assert.equal(f.rows.value[0].warehouseId, ''); assert.equal(f.calls.length, 0)
  assert.match(f.state.validate(), /第 1 行.*仓库/)
  f.rows.value = [{ materialId: '20', warehouseId: A }, { materialId: '20', warehouseId: B }]
  await tick()
  assert.deepEqual(f.calls, [[A, '20'], [B, '20']]); assert.equal(f.state.validate(), '')
  assert.equal(f.state.stockFor(f.rows.value[0]).availableStock, '8.1250')
  f.state.dispose()
})

test('选项失败不冒充空列表，保留选择，重试恢复；停用历史仓不可保存', async () => {
  const f = fixture({ getMaterialWarehouseOptions: async () => { throw new Error('仓库选项读取：网络失败') } })
  await f.state.loadWarehouses()
  assert.match(f.state.error.value, /仓库/); assert.equal(f.state.loaded.value, false)
  assert.equal(f.rows.value[0].warehouseId, A); assert.match(f.state.validate(), /仓库/)
  f.api.getMaterialWarehouseOptions = async () => [options[1]]
  await f.state.loadWarehouses(); await tick()
  assert.equal(f.state.loaded.value, true); assert.equal(f.state.error.value, '')
  assert.match(f.state.validate(), /第 1 行.*不可用/)
  assert.equal(f.rows.value[0].warehouseId, A); f.state.dispose()
})

test('合法零库存显示0；查询失败显示中文错误并可重试，不影响草稿数量规则', async () => {
  const f = fixture({ getMaterialWarehouseStock: async (w, m) => stock(w, m, 0) })
  await f.state.loadWarehouses(); await tick()
  assert.equal(f.state.stockFor(f.rows.value[0]).availableStock, 0)
  f.rows.value[0].qty = '999'; assert.equal(f.state.validate(), '')
  f.api.getMaterialWarehouseStock = async () => { throw new Error('仓库库存查询：读取失败') }
  await f.state.refreshStock(f.rows.value[0])
  assert.equal(f.state.stockFor(f.rows.value[0]).availableStock, null)
  assert.match(f.state.stockFor(f.rows.value[0]).error, /库存/)
  f.api.getMaterialWarehouseStock = async (w, m) => stock(w, m, '0.0000')
  await f.state.refreshStock(f.rows.value[0])
  assert.equal(f.state.stockFor(f.rows.value[0]).availableStock, '0.0000'); f.state.dispose()
})

test('切仓、切物料后旧请求不得覆盖新查询', async () => {
  const pending = []
  const f = fixture({ getMaterialWarehouseStock: (w, m) => new Promise((resolve) => pending.push({ w, m, resolve })) })
  await f.state.loadWarehouses(); await tick()
  f.rows.value[0].warehouseId = B; await tick()
  f.rows.value[0].materialId = '21'; await tick()
  assert.equal(pending.length, 3)
  pending[2].resolve(stock(B, '21', '3')); await tick()
  pending[0].resolve(stock(A, '20', '999')); pending[1].resolve(stock(B, '20', '888')); await tick()
  assert.equal(f.state.stockFor(f.rows.value[0]).availableStock, '3'); f.state.dispose()
})

test('删行及离开页面后未完成请求不得回填；另一行不串库存', async () => {
  const pending = []
  const f = fixture({ getMaterialWarehouseStock: (w, m) => new Promise((resolve) => pending.push({ w, m, resolve })) })
  f.rows.value.push({ materialId: '20', warehouseId: B }); await f.state.loadWarehouses(); await tick()
  const removed = f.rows.value.shift(), old = f.state.stockFor(removed); await tick()
  pending[0].resolve(stock(A, '20', '999')); await tick(); assert.equal(old.availableStock, null)
  const live = f.state.stockFor(f.rows.value[0]); f.state.dispose()
  pending[1].resolve(stock(B, '20', '888')); await tick(); assert.equal(live.availableStock, null)
})

test('领料权限撤回时清选项和库存，未完成读取不能重新填回', async () => {
  let finish
  const f = fixture({ getMaterialWarehouseStock: () => new Promise((resolve) => { finish = resolve }) })
  await f.state.loadWarehouses(); await tick()
  const rowState = f.state.stockFor(f.rows.value[0]); f.allowed.value = false; await tick()
  finish(stock()); await tick()
  assert.equal(rowState.availableStock, null); assert.equal(f.state.options.value.length, 0)
  assert.match(f.state.validate(), /权限/); f.state.dispose()
})

function formFixture(overrides = {}) {
  let unload = () => {}, loadPage
  const permissions = ['project:material-requisition:create', 'project:material-requisition:update']
  const auth = vue.reactive({ ready: true, permissions: [...permissions] }), snapshot = { allowed: true }, saved = [], details = []
  const allowed = { get value() { return snapshot.allowed }, set value(value) { auth.permissions = value ? [...permissions] : []; snapshot.allowed = value } }
  const warehouseApi = { getMaterialWarehouseOptions: async () => options, getMaterialWarehouseStock: async (w, m) => stock(w, m), warehouseFailure: (reason, node) => `${node}：${reason.message}` }
  const applicationApi = {
    getMaterialOptions: async () => [{ id: '20', label: '钢板' }],
    getApplicationDetail: async () => details[0],
    createMaterialApplication: async (data) => { saved.push(data); return '99' },
    updateMaterialApplication: async (id, data) => { saved.push({ id, ...data }); return true },
    ...overrides
  }
  const mocks = {
    '@/api/applications': applicationApi, '@/api/warehouse': warehouseApi,
    '@/api/projectProcess': { getProjectOptions: async () => [{ id: '1', name: '项目甲' }] },
    '@/platform/pageAccess': { requireSession: async () => true },
    '@/platform/permissions': { decidePermission: () => allowed.value ? 'allowed' : 'denied' },
    '@/stores/auth': { authState: auth, refreshAuth: async () => {} },
    '@/platform/navigation': { navigateBack: async () => {} },
    '@/domain/businessDisplay': { today: () => '2026-10-22', eventValue: v => v, fromCustomEntries: () => ({}), toCustomEntries: () => [] },
    '@dcloudio/uni-app': { onLoad: callback => { loadPage = callback }, onUnload: callback => { unload = callback } }
  }
  for (const name of ['BusinessDatePicker', 'AttachmentEditor', 'BusinessPicker', 'BusinessState', 'CustomFieldsEditor', 'PageHeader']) mocks[`@/components/${name}.vue`] = { default: {} }
  globalThis.uni = { showToast: () => {} }
  const page = loader(mocks)('pages/applications/form.vue').default.setup({}, { expose: () => {} })
  return { page, saved, details, allowed, auth, warehouseApi, loadPage: (...args) => loadPage(...args), dispose: () => unload() }
}

test('真实表单缺仓草稿不发送；两行同物料不同大ID仓完整提交', async () => {
  const f = formFixture(); f.loadPage({ kind: 'material' }); await tick()
  Object.assign(f.page.form, { ownerType: 'PROJECT', projectId: '1', requisitionNo: 'LL-1', materialItems: [{ materialId: '20', qty: '2', remark: '', warehouseId: '' }] })
  await f.page.save(); assert.equal(f.saved.length, 0); assert.match(f.page.error.value, /第 1 行.*仓库/)
  f.page.form.materialItems = [{ materialId: '20', qty: '2', remark: '', warehouseId: A }, { materialId: '20', qty: '3', remark: '留存', warehouseId: B }]
  await tick(); await f.page.save()
  assert.deepEqual(f.saved[0].items, [{ materialId: '20', qty: '2', remark: undefined, warehouseId: A }, { materialId: '20', qty: '3', remark: '留存', warehouseId: B }]); f.dispose()
})

test('真实编辑表单保留历史仓选择，仓库失效不会替换成首项', async () => {
  const f = formFixture()
  f.details.push({ kind: 'material', ownerType: 'PROJECT', number: 'LL-2', projectId: '1', availableActions: ['EDIT'], items: [{ materialId: '20', qty: '2', warehouseId: B, warehouseName: '成品库' }] })
  f.loadPage({ kind: 'material', id: '30' }); await tick()
  assert.equal(f.page.form.materialItems[0].warehouseId, B); await f.page.save()
  assert.equal(f.saved[0].items[0].warehouseId, B)
  f.warehouseApi.getMaterialWarehouseOptions = async () => [options[0]]
  await f.page.materialWarehouses.loadWarehouses(); await f.page.save()
  assert.equal(f.saved.length, 1); assert.equal(f.page.form.materialItems[0].warehouseId, B)
  assert.match(f.page.error.value, /不可用/); f.dispose()
})

test('真实表单仓库读取失败保留输入可重试；撤回写权限不能保存', async () => {
  const f = formFixture(); f.warehouseApi.getMaterialWarehouseOptions = async () => { throw new Error('仓库选项读取失败') }
  f.loadPage({ kind: 'material' }); await tick()
  assert.equal(f.page.ready.value, true)
  Object.assign(f.page.form, { ownerType: 'PROJECT', projectId: '1', requisitionNo: 'LL-3', materialItems: [{ materialId: '20', qty: '2', remark: '', warehouseId: A }] })
  await f.page.save(); assert.equal(f.saved.length, 0); assert.match(f.page.error.value, /仓库/)
  f.warehouseApi.getMaterialWarehouseOptions = async () => options
  await f.page.materialWarehouses.loadWarehouses(); f.allowed.value = false; await f.page.save()
  assert.equal(f.saved.length, 0); assert.match(f.page.error.value, /权限/); assert.equal(f.page.form.requisitionNo, 'LL-3'); f.dispose()
})

test('已就绪表单刷新权限快照后清除仓库与库存，即使权限判断来自非响应式存储', async () => {
  const f = formFixture(); f.loadPage({ kind: 'material' }); await tick()
  Object.assign(f.page.form, { ownerType: 'PROJECT', projectId: '1', requisitionNo: 'LL-4', materialItems: [{ materialId: '20', qty: '2', remark: '', warehouseId: A }] })
  await tick()
  const rowState = f.page.materialWarehouses.stockFor(f.page.form.materialItems[0])
  assert.equal(rowState.availableStock, '8.1250'); assert.equal(f.page.materialWarehouses.options.value.length, 2)
  f.allowed.value = false; await tick()
  assert.equal(f.auth.ready, true)
  assert.equal(f.page.materialWarehouses.options.value.length, 0)
  assert.equal(rowState.availableStock, null)
  assert.equal(f.page.form.materialItems[0].warehouseId, A)
  await f.page.save(); assert.equal(f.saved.length, 0); assert.match(f.page.error.value, /权限/); f.dispose()
})

const textContent = (node) => (node.text || '') + node.children.map(textContent).join('')
const findNodes = (node, predicate) => [...(predicate(node) ? [node] : []), ...node.children.flatMap(child => findNodes(child, predicate))]
function mountHost(component) {
  const makeNode = (type, text = '') => ({ type, text, tagName: type.toUpperCase(), value: '', props: {}, children: [], parent: null,
    listeners: new Map(), addEventListener(name, callback) { this.listeners.set(name, callback) }, removeEventListener(name) { this.listeners.delete(name) } })
  const renderer = vue.createRenderer({
    createElement: type => makeNode(type), createText: text => makeNode('#text', text), createComment: text => makeNode('#comment', text),
    insert(node, parent, anchor = null) { if (node.parent) this.remove(node); node.parent = parent; const at = parent.children.indexOf(anchor); parent.children.splice(at < 0 ? parent.children.length : at, 0, node) },
    remove(node) { if (node.parent) node.parent.children.splice(node.parent.children.indexOf(node), 1); node.parent = null },
    setText(node, text) { node.text = text }, setElementText(node, text) { node.text = text; node.children = [] },
    patchProp(node, key, _previous, next) { node.props[key] = next }, parentNode: node => node.parent,
    nextSibling: node => node.parent?.children[node.parent.children.indexOf(node) + 1] || null
  })
  const host = makeNode('root'), app = renderer.createApp(component); app.mount(host)
  return { host, app }
}

test('真实详情模板逐行显示仓名，不展示内部仓库编号或请求仓库选项', async () => {
  let loadPage
  const placeholder = { default: vue.defineComponent({ setup: () => () => vue.h('placeholder') }) }
  const mocks = {
    '@/api/applications': { getApplicationDetail: async () => ({ id: '1', kind: 'material', number: 'LL-1', items: [
      { id: '1', materialName: '钢板', qty: '1', warehouseId: A, warehouseName: '物料库' },
      { id: '2', materialName: '钢板', qty: '2', warehouseId: B, warehouseName: '成品库' }
    ] }), purchaseLineAmount: () => '0', isGeneralPlanProcessConfigured: async () => true },
    '@/platform/pageAccess': { requireSession: async () => true },
    '@/platform/navigation': { navigateBack: async () => {}, navigateTo: async () => {} },
    '@/domain/businessDisplay': { formatDate: () => '—', formatNumber: v => String(v) },
    '@/domain/businessLabels': { businessStatusLabel: () => '草稿', businessStatusTone: () => 'muted', businessTypeLabel: () => '领料' },
    '@dcloudio/uni-app': { onLoad: callback => { loadPage = callback }, onUnload: () => {} },
    '@/platform/request': { request: async () => ({ requisitionId: '1', requisitionNo: 'LL-1', ownerType: 'PROJECT', projectId: '1', summary: { resultStatus: 'NOT_POSTED', outboundTime: null, costDate: null, originalBookingAmount: null, effectiveAmount: null }, warehouses: [] }) },
    '@/components/AttachmentEditor.vue': placeholder, '@/components/PageHeader.vue': placeholder, '@/components/BusinessState.vue': placeholder,
    '@/api/warehouse': { getMaterialWarehouseOptions: () => { assert.fail('查看详情不应额外查询仓库') } }
  }
  const { host, app } = mountHost(loader(mocks, true)('pages/applications/detail.vue').default)
  try {
    loadPage({ kind: 'material', id: '1' }); await tick()
    assert.match(textContent(host), /领料仓库：物料库/); assert.match(textContent(host), /领料仓库：成品库/)
    assert.doesNotMatch(textContent(host), /900719925474099[34]/)
    assert.equal(findNodes(host, n => n.props.class === 'application-item').length, 2)
  } finally { app.unmount() }
})

test('真实领料表单模板展示仓库选择及零库存；采购表单不请求或显示仓库', async () => {
  for (const kind of ['material', 'purchase']) {
    let loadPage, unload = () => {}, optionReads = 0
    const placeholder = { default: vue.defineComponent({ setup: () => () => vue.h('placeholder') }) }
    const mocks = {
      '@/api/applications': { getMaterialOptions: async () => [{ id: '20', label: '钢板' }], getApplicationDetail: async () => ({ kind, ownerType: 'PROJECT', number: 'LL-1', projectId: '1', planType: 'purchase', availableActions: ['EDIT'], items: [{ materialId: '20', warehouseId: A, warehouseName: '物料库', qty: '3' }], purchaseItems: [{ materialId: '20', qty: '3', ownerType: 'COMPANY' }] }) },
      '@/api/warehouse': { getMaterialWarehouseOptions: async () => { optionReads++; return options }, getMaterialWarehouseStock: async (w, m) => stock(w, m, 0), warehouseFailure: () => '失败' },
      '@/api/projectProcess': { getProjectOptions: async () => [{ id: '1', name: '项目甲' }] },
      '@/platform/pageAccess': { requireSession: async () => true },
      '@/platform/permissions': { decidePermission: () => 'allowed' },
      '@/stores/auth': { authState: { ready: true, permissions: ['*:*:*'] }, refreshAuth: async () => {} },
      '@/platform/navigation': { navigateBack: async () => {} },
      '@/domain/businessDisplay': { today: () => '2026-10-22', eventValue: v => v, fromCustomEntries: () => ({}), toCustomEntries: () => [] },
      '@dcloudio/uni-app': { onLoad: callback => { loadPage = callback }, onUnload: callback => { unload = callback } }
    }
    for (const name of ['BusinessDatePicker', 'AttachmentEditor', 'BusinessState', 'CustomFieldsEditor', 'PageHeader']) mocks[`@/components/${name}.vue`] = placeholder
    mocks['@/components/BusinessPicker.vue'] = { default: vue.defineComponent({ props: ['modelValue', 'options', 'title'], setup: props => () => vue.h('picker', { title: props.title }, props.options.find(item => item.value === props.modelValue)?.label || '请选择') }) }
    const { host, app } = mountHost(loader(mocks, true)('pages/applications/form.vue').default)
    try {
      loadPage({ kind, id: '1' }); await tick()
      if (kind === 'material') {
        assert.equal(optionReads, 1); assert.match(textContent(host), /所选仓可用库存 0 张/)
        assert.equal(findNodes(host, node => node.type === 'picker' && node.props.title === '选择领料仓库')[0].text, '物料库')
      } else {
        assert.equal(optionReads, 0); assert.doesNotMatch(textContent(host), /领料仓库|所选仓可用库存/)
      }
    } finally { unload(); app.unmount() }
  }
})
