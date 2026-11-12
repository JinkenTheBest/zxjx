import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { createRequire } from 'node:module'
import ts from 'typescript'
import * as Vue from 'vue'
import { parse, compileScript, compileTemplate } from 'vue/compiler-sfc'
import { renderToString } from 'vue/server-renderer'
import { createLatestRequest } from '../../src/views/project/foundation/latestRequest.mjs'
import { confirmProjectAction } from '../../src/views/project/shared/confirmProjectAction.mjs'
import * as quantity from '../../src/views/project/shared/quantity.mjs'

const require = createRequire(import.meta.url)
const folder = '../../src/views/project/material/inbound/'
const W1 = '9007199254740993'
const W2 = '9007199254740994'
const warehouses = [{ id: W1, name: '物料库', code: 'WL', status: 0 }, { id: W2, name: '成品库', code: 'CP', status: 0 }]
const deferred = () => { let resolve; let reject; const promise = new Promise((yes, no) => { resolve = yes; reject = no }); return { promise, resolve, reject } }
const Generic = Vue.defineComponent({ setup: (_, { slots }) => () => Vue.h('div', slots.default?.()) })
const Table = Vue.defineComponent({ props: ['data'], setup(props, { slots }) { Vue.provide('rows', props); return () => Vue.h('div', slots.default?.()) } })
const Column = Vue.defineComponent({ props: ['prop', 'formatter', 'type', 'label'], setup(props, { slots }) { const table = Vue.inject('rows'); return () => Vue.h('div', { 'data-column': props.label }, [Vue.h('span', props.label), ...(table?.data || []).map((row, index) => slots.default?.({ row, $index: index }) ?? (props.formatter ? props.formatter(row, {}, row[props.prop]) : String(row[props.prop] ?? '')))]) } })

function loadTs(path, deps) {
  const source = readFileSync(new URL(`../../src/${path}`, import.meta.url), 'utf8')
  const code = ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }).outputText
  const module = { exports: {} }
  new Function('require', 'module', 'exports', code)(id => { if (!(id in deps)) throw new Error(`Missing dependency ${id}`); return deps[id] }, module, module.exports)
  return module.exports
}
const batchDisplay = loadTs('views/project/warehouse/warehouseBatchDisplay.ts', {
  '@/views/project/shared/quantity.mjs': quantity,
  './warehouseError': loadTs('views/project/warehouse/warehouseError.ts', {})
})

function harness(file = 'PurchaseInboundForm.vue', inputProps = { warehouseId: W1 }, grantedPermissions = ['query', 'create', 'update', 'delete']) {
  const permissions = new Set(grantedPermissions.map(action => `project:product-inbound:${action}`))
  const props = Vue.reactive({ embedded: false, ...inputProps })
  const pageCalls = []
  const page = { get: async params => { pageCalls.push(structuredClone(params)); return { list: [], total: 0 } } }
  const calls = [], warnings = []
  const purchase = {
    planProjects: async () => [{ id: '11', ownerType: 'PROJECT', projectName: '项目甲' }],
    planItems: async () => [{ id: '101', materialId: '31', materialName: '钢材', qty: '10', receivedQty: '0', remainingQty: '10' }, { id: '102', materialId: '31', materialName: '钢材', qty: '10', receivedQty: '0', remainingQty: '10' }],
    create: async data => { calls.push(['create', structuredClone(data)]); return '90' },
    update: async data => { calls.push(['update', structuredClone(data)]); return true }
  }
  const product = {
    createInbound: async data => { calls.push(['create', structuredClone(data)]); return '90' },
    updateInbound: async data => { calls.push(['update', structuredClone(data)]); return true }
  }
  const warehouse = { getWarehouseSimpleList: async () => structuredClone(warehouses) }
  const source = readFileSync(new URL(folder + file, import.meta.url), 'utf8')
  const { descriptor } = parse(source)
  const script = compileScript(descriptor, { id: file, genDefaultAs: '__page' })
  const template = compileTemplate({ source: descriptor.template.content, filename: file, id: file, compilerOptions: { bindingMetadata: script.bindings } })
  assert.deepEqual(template.errors, [])
  const code = ts.transpileModule(`${script.content}\n${template.code}\n__page.render = render; export default __page`, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022, esModuleInterop: true } }).outputText
  const deps = {
    vue: Vue, dayjs: require('dayjs'),
    '@/api/project/purchaseInbound': { PurchaseInboundApi: purchase },
    '@/api/project/warehouse': { ProjectWarehouseApi: warehouse },
    '@/api/project/material/inbound': { ProjectProductInboundApi: product, getUnifiedInboundPage: params => page.get(params) },
    '@/api/project/quality/acceptance': { ProjectAcceptanceApi: { getInboundCapacity: async () => [{ acceptanceRecordId: '51', acceptanceNo: 'YS-51', availableQty: '3', qualifiedQty: '5', inboundQty: '2' }] } },
    '@/utils/numberDisplay': { formatDecimalDisplay: value => value ?? '—' },
    '@/views/project/warehouse/warehouseBatchDisplay': batchDisplay,
    '@/utils/dateDisplay': { formatDisplayDate: value => value || '2026-10-22', formatDisplayDateTime: String },
    '@/utils/permission': { checkPermi: keys => keys.some(key => permissions.has(key)) },
    '@/views/project/foundation/latestRequest.mjs': { createLatestRequest },
    '@/views/project/shared/confirmProjectAction.mjs': { confirmProjectAction },
    '@/views/project/shared/quantity.mjs': quantity,
    '@/views/project/productOutbound/quantity.mjs': quantity
  }
  const exports = {}
  new Function('require', 'exports', 'ref', 'reactive', 'computed', 'onMounted', 'nextTick', 'useMessage', code)(
    id => { if (id === './InboundReversalDialog.vue') return Vue.defineComponent({ props: ['warehouseId', 'refreshList'], setup: () => () => Vue.h('div') }); if (id.endsWith('.vue')) return Generic; if (!(id in deps)) throw new Error(`Missing dependency ${id}`); return deps[id] }, exports,
    Vue.ref, Vue.reactive, Vue.computed, () => {}, Vue.nextTick,
    () => ({ success() {}, warning: value => warnings.push(value), confirm: async () => true })
  )
  const component = exports.default
  const state = component.setup(props, { expose() {}, emit() {} })
  return { state, calls, warnings, purchase, product, warehouse, component, props, page, pageCalls }
}

async function preparePurchase(h) {
  await h.state.open({ warehouseId: W1 })
  Object.assign(h.state.form, { inboundNo: 'CG-01', planApprovalId: '1', inboundDate: '2026-10-22' })
  await h.state.loadProjects()
  h.state.selectedOwner.value = 'PROJECT:11'
  await h.state.changeOwner()
}
function acceptanceRow(warehouseId = W1, qty = '1') {
  return { acceptanceRecordId: '51', materialId: '31', warehouseId, productName: '转子', specModel: 'M1', unit: '件', qty, unitPrice: '1.25', remark: '' }
}
async function prepareAcceptance(h) {
  h.state.queryParams.projectId = '11'
  await h.state.openCreate()
  Object.assign(h.state.formData, { inboundNo: 'YSRK-01', inboundDate: '2026-10-22', items: [acceptanceRow()] })
}
function draft(items) { return { id: '90', status: 'draft', batchStatus: 'NOT_CONFIRMED', ownerType: 'PROJECT', projectId: '11', inboundNo: 'RK-90', inboundDate: '2026-10-22', createTime: '2026-10-22', items } }

test('PH2-030 采购固定本仓且主动勾选来源行，仅所选行全量提交长仓库编号', async () => {
  const h = harness(); await preparePurchase(h)
  assert.deepEqual(h.state.rows.value.map(row => [row.warehouseId, row.selected]), [[W1, false], [W1, false]])
  await h.state.save()
  assert.equal(h.calls.length, 0); assert.match(h.state.error.value, /勾选|选择.*明细/)
  h.state.rows.value[1].selected = true
  await h.state.save()
  assert.equal(h.calls[0][1].warehouseId, W1)
  assert.deepEqual(h.calls[0][1].items, [{ planItemId: '102', qty: '10', warehouseId: W1 }])
})

test('PH2-030 采购编辑按来源ID恢复原选行，容量重新排序不多选不丢失', async () => {
  const h = harness()
  h.purchase.get = async () => ({ ...draft([{ planItemId: '102', qty: '10', warehouseId: W1 }]), planApprovalId: '1' })
  await h.state.open({ id: '90', warehouseId: W1 })
  assert.deepEqual(h.state.rows.value.map(row => [row.id, row.selected]), [['101', false], ['102', true]])
  const source = await h.purchase.planItems()
  h.purchase.planItems = async () => source.toReversed()
  await h.state.loadCapacity(); await h.state.save()
  assert.equal(h.calls[0][0], 'update')
  assert.deepEqual(h.calls[0][1].items, [{ planItemId: '102', qty: '10', warehouseId: W1 }])
})

test('PH2-030 采购已收、部分剩余和异常容量均不可选，不允许分批数量', async () => {
  const h = harness(); await preparePurchase(h)
  const row = h.state.rows.value[0]
  row.selected = true
  for (const values of [{ receivedQty: '1', remainingQty: '9' }, { receivedQty: '0', remainingQty: '9' }, { receivedQty: null, remainingQty: '10' }]) {
    Object.assign(row, values)
    assert.equal(h.state.canSelectSource(row), false)
    await h.state.save(); assert.equal(h.calls.length, 0); assert.match(h.state.error.value, /全量|已入库|数量|未返回/)
  }
  Object.assign(row, { receivedQty: '0', remainingQty: '10', receiveQty: '1' })
  await h.state.save(); assert.equal(h.calls.length, 0); assert.match(h.state.error.value, /全量/)
})

test('PH2-030 采购丢失已选来源明细时显式阻断，不能静默保存其余行', async () => {
  const h = harness(); await preparePurchase(h)
  h.state.rows.value.forEach(row => { row.selected = true })
  const source = await h.purchase.planItems()
  h.purchase.planItems = async () => source.slice(0, 1)
  await h.state.loadCapacity(); await h.state.save()
  assert.equal(h.calls.length, 0); assert.match(h.state.capacityError.value, /来源.*不存在|来源.*变化|明细.*变化/)
})

test('PH2-030 采购仓库读取失败阻断提交，重试保留选择及输入', async () => {
  const h = harness(); await preparePurchase(h)
  h.state.rows.value[0].selected = true
  h.warehouse.getWarehouseSimpleList = async () => { throw new Error('internal connection stack') }
  await h.state.loadWarehouses()
  assert.match(h.state.warehouseError.value, /仓库.*重试/); assert.doesNotMatch(h.state.warehouseError.value, /internal|stack/)
  await h.state.save(); assert.equal(h.calls.length, 0)
  h.warehouse.getWarehouseSimpleList = async () => warehouses
  await h.state.loadWarehouses()
  assert.deepEqual(h.state.rows.value.map(row => [row.selected, row.warehouseId]), [[true, W1], [false, W1]])
  assert.equal(h.state.form.inboundNo, 'CG-01')
})

test('PH2-030 采购过期草稿响应不得覆盖后打开的另一仓新建表单', async () => {
  const h = harness(); const pending = deferred()
  h.purchase.get = () => pending.promise
  const opening = h.state.open({ id: '90', warehouseId: W1 })
  const newOpening = h.state.open({ warehouseId: W2 })
  h.state.form.inboundNo = '新建保留'
  pending.resolve({ ...draft([]), planApprovalId: '1' }); await Promise.all([opening, newOpening])
  assert.equal(h.state.form.inboundNo, '新建保留'); assert.equal(h.state.form.id, undefined)
  assert.equal(h.state.form.warehouseId, W2)
})

test('PH2-030 验收入库固定本仓，同物料明细不合并且保留业务字段', async () => {
  const h = harness('index.vue'); await prepareAcceptance(h)
  assert.equal(h.state.createInboundItem().warehouseId, W1)
  Object.assign(h.state.formData, { items: [acceptanceRow(W1), acceptanceRow(W1, '2')], deliveryUnit: '供货单位', remark: '本次备注', customData: { 合同: 'HT-1' } })
  await h.state.submitInbound('save')
  assert.equal(h.calls.length, 1); assert.equal(h.calls[0][1].warehouseId, W1)
  assert.deepEqual(h.calls[0][1].items.map(row => [row.materialId, row.warehouseId, row.qty]), [['31', W1, '1'], ['31', W1, '2']])
  assert.equal(h.calls[0][1].deliveryUnit, '供货单位'); assert.equal(h.calls[0][1].remark, '本次备注')
  assert.deepEqual(h.calls[0][1].customData, { 合同: 'HT-1' })
})

test('PH2-030 验收入库缺仓和混仓均拒绝，仍校验同一验收批次剩余合格量', async () => {
  const h = harness('index.vue'); await prepareAcceptance(h)
  for (const warehouseId of ['', W2]) {
    h.state.formData.items = [acceptanceRow(warehouseId)]
    await h.state.submitInbound('save'); assert.equal(h.calls.length, 0); assert.match(h.warnings.at(-1), /仓库|当前仓/)
  }
  h.state.formData.items = [acceptanceRow(W1, '2'), acceptanceRow(W1, '2')]
  await h.state.submitInbound('save'); assert.equal(h.calls.length, 0); assert.match(h.warnings.at(-1), /合计超过剩余/)
})

test('PH2-030 验收草稿回填本仓，仓库加载失败及过期响应保留输入', async () => {
  const h = harness('index.vue')
  h.product.getInbound = async () => draft([acceptanceRow(W1), acceptanceRow(W1, '2')])
  await h.state.openEdit('90')
  assert.deepEqual(h.state.formData.items.map(row => row.warehouseId), [W1, W1])
  const pending = deferred(); h.warehouse.getWarehouseSimpleList = () => pending.promise
  const old = h.state.loadWarehouses()
  h.warehouse.getWarehouseSimpleList = async () => { throw new Error('SQL detail') }
  await h.state.loadWarehouses()
  pending.resolve([{ id: '99', name: '旧响应' }]); await old
  assert.match(h.state.warehouseError.value, /仓库.*重试/)
  await h.state.submitInbound('save'); assert.equal(h.calls.length, 0)
  assert.equal(h.state.formData.inboundNo, 'RK-90')
  h.warehouse.getWarehouseSimpleList = async () => warehouses
  await h.state.loadWarehouses(); await h.state.submitInbound('save')
  assert.equal(h.calls[0][0], 'update'); assert.equal(h.calls[0][1].warehouseId, W1)
})

for (const file of ['PurchaseInboundForm.vue', 'index.vue']) {
  test(`PH2-030 ${file} 无当前仓不能新建，不能回落首个仓`, async () => {
    const h = harness(file, {})
    if (file === 'index.vue') { await h.state.openCreate(); assert.equal(h.state.formDialogVisible.value, false) }
    else { await h.state.open({ warehouseId: '' }); assert.equal(h.state.visible.value, false) }
    assert.match(h.warnings.at(-1), /仓库详情/); assert.equal(h.calls.length, 0)
  })
  test(`PH2-030 ${file} 编辑不属于当前仓的原单拒绝且不改写仓库`, async () => {
    const h = harness(file)
    if (file === 'index.vue') {
      h.product.getInbound = async () => draft([acceptanceRow(W2)])
      await h.state.openEdit('90'); assert.match(h.state.formLoadErrorMessage.value, /当前仓库/)
      await h.state.submitInbound('save')
    } else {
      h.purchase.get = async () => ({ ...draft([{ planItemId: '101', qty: '10', warehouseId: W2 }]), planApprovalId: '1' })
      await h.state.open({ id: '90', warehouseId: W1 }); assert.match(h.state.error.value, /当前仓库/)
      await h.state.save()
    }
    assert.equal(h.calls.length, 0)
  })
  test(`PH2-030 ${file} 当前仓停用或不在可用选项时阻断办理`, async () => {
    const h = harness(file)
    h.warehouse.getWarehouseSimpleList = async () => warehouses.filter(item => item.id !== W1)
    if (file === 'index.vue') await prepareAcceptance(h)
    else await preparePurchase(h)
    assert.match(h.state.warehouseError.value, /当前仓库.*不可用/)
    assert.equal(h.calls.length, 0)
  })
}

test('PH2-030 仓库分页传递完整长ID并屏蔽过期响应，失败中文可重试', async () => {
  const h = harness('index.vue'); const pending = deferred()
  h.page.get = async params => { h.pageCalls.push(structuredClone(params)); return params.warehouseId === W1 ? pending.promise : { list: [], total: 2 } }
  const old = h.state.getList()
  h.props.warehouseId = W2
  await h.state.getList(); pending.resolve({ list: [], total: 99 }); await old
  assert.deepEqual(h.pageCalls.map(params => params.warehouseId), [W1, W2]); assert.equal(h.state.total.value, 2)
  h.page.get = async () => { throw new Error('SQL stack') }
  await h.state.getList(); assert.match(h.state.errorMessage.value, /入库列表.*重新加载/)
  assert.doesNotMatch(h.state.errorMessage.value, /SQL|stack/); assert.equal(h.state.total.value, 2)
  h.page.get = async () => ({ list: [], total: 3 })
  await h.state.getList(); assert.equal(h.state.total.value, 3); assert.equal(h.state.errorMessage.value, '')
})

test('PH2-030 非法仓库上下文不能降级为全仓查询', async () => {
  const h = harness('index.vue', { warehouseId: 'not-a-warehouse' })
  await h.state.getList(); assert.equal(h.pageCalls.length, 0); assert.match(h.state.errorMessage.value, /仓库/)
})

for (const file of ['PurchaseInboundForm.vue', 'index.vue']) {
  test(`PH2-030 ${file} 保存处理中禁止重复提交`, async () => {
    const h = harness(file); const pending = deferred()
    if (file === 'index.vue') { await prepareAcceptance(h); h.product.createInbound = async data => { h.calls.push(['create', data]); return pending.promise } }
    else { await preparePurchase(h); h.state.rows.value.forEach(row => { row.selected = true }); h.purchase.create = async data => { h.calls.push(['create', data]); return pending.promise } }
    const submit = () => file === 'index.vue' ? h.state.submitInbound('save') : h.state.save()
    const first = submit(); await submit(); assert.equal(h.calls.length, 1)
    pending.resolve('90'); await first
  })
}

for (const file of ['PurchaseInboundDetail.vue', 'index.vue']) {
  test(`PH2-030 ${file} 真实模板逐行展示两个仓库名称，不展示技术编号或默认仓库`, async () => {
    const h = harness(file)
    h.state.detail.value = draft([{ ...acceptanceRow(W1), warehouseName: '物料库', materialName: '钢材' }, { ...acceptanceRow(W2), warehouseName: '成品库', materialName: '钢材' }])
    if (file === 'index.vue') h.state.detailDrawerVisible.value = true
    else h.state.visible.value = true
    h.component.setup = () => h.state
    const app = Vue.createSSRApp(h.component, file === 'index.vue' ? h.props : {})
    for (const name of ['ContentWrap', 'Icon', 'el-form', 'el-form-item', 'el-input', 'el-select', 'el-option', 'el-tag', 'el-button', 'el-alert', 'el-date-picker', 'Pagination', 'ProjectSelect', 'MaterialSelect', 'CustomFieldsEditor', 'Dialog', 'el-drawer', 'el-checkbox']) app.component(name, Generic)
    app.component('el-table', Table); app.component('el-table-column', Column)
    app.directive('loading', {}); app.directive('hasPermi', {})
    const html = await renderToString(app)
    assert.match(html, /物料库/); assert.match(html, /成品库/)
    assert.doesNotMatch(html, /默认仓库|900719925474099[34]/)
  })
}

test('PH2-030 嵌入仓库详情隐藏大页头但保留两类入库按钮', async () => {
  const h = harness('index.vue', { warehouseId: W1, embedded: true })
  h.component.setup = () => h.state
  const app = Vue.createSSRApp(h.component, h.props)
  for (const name of ['ContentWrap', 'Icon', 'el-form', 'el-form-item', 'el-input', 'el-select', 'el-option', 'el-tag', 'el-button', 'el-alert', 'el-date-picker', 'Pagination', 'Dialog', 'el-drawer']) app.component(name, Generic)
  app.component('el-table', Table); app.component('el-table-column', Column)
  app.directive('loading', {}); app.directive('hasPermi', {})
  const html = await renderToString(app)
  assert.doesNotMatch(html, /class="inbound-hero"/)
  assert.match(html, /新增验收入库/); assert.match(html, /新增采购入库/)
})

for (const file of ['PurchaseInboundForm.vue', 'index.vue']) {
  test(`PH2-030 ${file} 保存失败保留输入并显示中文业务节点`, async () => {
    const h = harness(file)
    if (file === 'index.vue') {
      await prepareAcceptance(h)
      h.product.createInbound = async () => { throw new Error('SQL connection stack') }
      await h.state.submitInbound('save')
      assert.equal(h.state.formData.inboundNo, 'YSRK-01')
      assert.match(h.state.formSubmitErrorMessage.value, /验收入库保存失败/)
      assert.doesNotMatch(h.state.formSubmitErrorMessage.value, /SQL|stack/)
      assert.equal(h.state.formDialogVisible.value, true)
    } else {
      await preparePurchase(h); h.state.rows.value[0].selected = true
      h.purchase.create = async () => { throw new Error('SQL connection stack') }
      await h.state.save()
      assert.equal(h.state.form.inboundNo, 'CG-01'); assert.equal(h.state.rows.value[0].selected, true)
      assert.match(h.state.error.value, /采购入库保存失败/); assert.doesNotMatch(h.state.error.value, /SQL|stack/)
      assert.equal(h.state.visible.value, true)
    }
  })
  test(`PH2-030 ${file} 旧保存响应不覆盖新表单或解除新提交状态`, async () => {
    const h = harness(file); const pending = deferred()
    let saving
    if (file === 'index.vue') {
      await prepareAcceptance(h); h.product.createInbound = () => pending.promise
      saving = h.state.submitInbound('save')
      await h.state.openCreate(); h.state.formData.inboundNo = '新草稿'; h.state.formSubmitting.value = true
      pending.resolve('90'); await saving
      assert.equal(h.state.formSourceId.value, undefined); assert.equal(h.state.formData.inboundNo, '新草稿')
      assert.equal(h.state.formSubmitting.value, true); assert.equal(h.state.formDialogVisible.value, true)
    } else {
      await preparePurchase(h); h.state.rows.value[0].selected = true; h.purchase.create = () => pending.promise
      saving = h.state.save()
      await h.state.open({ warehouseId: W2 }); h.state.form.inboundNo = '新草稿'; h.state.busy.value = true
      pending.resolve('90'); await saving
      assert.equal(h.state.form.id, undefined); assert.equal(h.state.form.inboundNo, '新草稿')
      assert.equal(h.state.form.warehouseId, W2); assert.equal(h.state.busy.value, true); assert.equal(h.state.visible.value, true)
    }
  })
}

test('PH2-030 采购同物料不同来源行不合并，篡改某行仓库拒绝保存', async () => {
  const h = harness(); await preparePurchase(h)
  h.state.rows.value.forEach(row => { row.selected = true })
  h.state.rows.value[1].warehouseId = W2
  await h.state.save(); assert.equal(h.calls.length, 0); assert.match(h.state.error.value, /仓库/)
  h.state.rows.value[1].warehouseId = W1
  await h.state.save()
  assert.deepEqual(h.calls[0][1].items, [{ planItemId: '101', qty: '10', warehouseId: W1 }, { planItemId: '102', qty: '10', warehouseId: W1 }])
})

test('PH2-030 仅新增权限可办理但不查询列表，完全无权限也不发列表请求', async () => {
  const createOnly = harness('index.vue', { warehouseId: W1, embedded: true }, ['create'])
  await createOnly.state.getList()
  assert.equal(createOnly.pageCalls.length, 0); assert.match(createOnly.state.errorMessage.value, /查看权限/)
  assert.equal(createOnly.state.canCreate.value, true); assert.equal(createOnly.state.canUpdate.value, false)
  await createOnly.state.openCreate(); assert.equal(createOnly.state.formDialogVisible.value, true)
  const none = harness('index.vue', { warehouseId: W1, embedded: true }, [])
  await none.state.getList()
  assert.equal(none.pageCalls.length, 0); assert.equal(none.state.canCreate.value, false)
  assert.equal(none.state.canUpdate.value, false); assert.equal(none.state.canDelete.value, false)
})

for (const inboundType of ['purchase', 'acceptance']) for (const kind of ['confirm', 'delete']) {
  test(`PH2-036 ${inboundType} 草稿${kind}仍校验状态并调用原接口`, async () => {
    const h = harness('index.vue'), calls = []
    h.purchase.get = async () => draft([])
    h.product.getInbound = async () => draft([acceptanceRow()])
    h.purchase.confirm = h.product.confirmInbound = async id => { calls.push(['confirm', id]); return true }
    h.purchase.delete = h.product.deleteInbound = async id => { calls.push(['delete', id]); return true }
    await h.state.executeRowAction({ ...draft([]), inboundType }, kind)
    assert.deepEqual(calls, [[kind, '90']]); assert.equal(h.state.actionErrorMessage.value, '')
    h.purchase.get = async () => ({ ...draft([]), status: 'confirmed' })
    h.product.getInbound = async () => ({ ...draft([acceptanceRow()]), status: 'confirmed' })
    await h.state.executeRowAction({ ...draft([]), inboundType }, kind)
    assert.equal(calls.length, 1); assert.match(h.state.actionErrorMessage.value, /状态.*草稿/)
  })
}

test('PH2-036 入库入口向独立冲销弹窗传原单，流程设置沿原object-def权限', async () => {
  const h = harness('index.vue'), opened = []
  assert.ok(h.state.reversalRef, '独立冲销申请弹窗尚未接线')
  h.state.reversalRef.value = { open: row => opened.push(row) }
  const row = { ...draft([]), inboundType: 'purchase', status: 'confirmed' }
  await h.state.openReversal(row); assert.deepEqual(opened, [row])
  assert.equal(h.state.canConfigureReversalProcess.value, false)
})


test('PH2-029 D1 公司草稿恢复已授权来源与勾选行，保存明确公司且无项目价额', async () => {
  const h = harness()
  h.purchase.get = async () => ({ ...draft([{ planItemId: '102', qty: '10', warehouseId: W1 }]), ownerType: 'COMPANY', projectId: null, projectName: '公司', planApprovalId: '9007199254740995', planNo: 'CG-COMPANY-01' })
  h.purchase.planProjects = async () => [{ id: null, ownerType: 'COMPANY', projectName: '公司采购' }]
  h.purchase.planItems = async () => [{ id: '102', ownerType: 'COMPANY', projectId: null, materialId: '31', materialName: '钢材', qty: '10.0000', receivedQty: '0', remainingQty: '10.0000', unitPrice: '99.25', amount: '992.50' }]
  await h.state.open({ id: '90', warehouseId: W1 })
  assert.equal(h.state.selectedOwner.value, 'COMPANY')
  assert.deepEqual(h.state.selectedSource.value, { id: '9007199254740995', planNo: 'CG-COMPANY-01' })
  assert.equal(h.state.rows.value[0].selected, true)
  await h.state.save()
  assert.equal(h.calls[0][0], 'update'); const data = h.calls[0][1]
  assert.equal(data.ownerType, 'COMPANY'); assert.equal(Object.hasOwn(data, 'projectId'), false)
  assert.deepEqual(data.items, [{ planItemId: '102', qty: '10', warehouseId: W1 }])
})

test('PH2-029 D1 切公司清项目来源与旧行，迟到容量不能恢复项目数据', async () => {
  const h = harness(); await preparePurchase(h); h.state.rows.value[0].selected = true
  const pending = deferred(); h.purchase.planItems = () => pending.promise
  const old = h.state.loadCapacity()
  h.state.sourceOwnerType.value = 'COMPANY'; h.state.changeSourceType()
  assert.equal(h.state.form.planApprovalId, ''); assert.equal(h.state.form.projectId, '')
  assert.equal(h.state.selectedOwner.value, ''); assert.deepEqual(h.state.rows.value, [])
  pending.resolve([{ id: '101', ownerType: 'PROJECT', materialName: '旧项目', qty: '10', receivedQty: '0', remainingQty: '10' }]); await old
  assert.deepEqual(h.state.rows.value, []); assert.equal(h.state.capacityLoading.value, false)
})

test('PH2-029 D1 采购来源及本次数量仅允许正整数，不因旧四位小数放开分数', async () => {
  const h = harness(); await preparePurchase(h)
  const row = h.state.rows.value[0]; row.selected = true
  Object.assign(row, { qty: '1.25', receiveQty: '1.25', remainingQty: '1.25' })
  assert.equal(h.state.canSelectSource(row), false)
  await h.state.save(); assert.equal(h.calls.length, 0); assert.match(h.state.error.value, /正整数/)
})

async function renderInbound(h) {
  h.component.setup = () => h.state
  const app = Vue.createSSRApp(h.component, h.props)
  for (const name of ['ContentWrap', 'Icon', 'el-form', 'el-form-item', 'el-input', 'el-select', 'el-option', 'el-tag', 'el-button', 'el-alert', 'el-date-picker', 'Pagination', 'ProjectSelect', 'MaterialSelect', 'CustomFieldsEditor', 'Dialog', 'el-checkbox']) app.component(name, Generic)
  app.component('ElDrawer', Vue.defineComponent({ setup: (_, { attrs, slots }) => { h.drawerEvents = attrs; return () => Vue.h('div', slots.default?.()) } }))
  app.component('ElTable', Table); app.component('ElTableColumn', Column)
  app.directive('loading', {}); app.directive('hasPermi', {})
  return renderToString(app)
}

test('PH2-029 D1 公司列表详情真实模板明确归属，query不增加操作权限', async () => {
  const value = { ...draft([{ ...acceptanceRow(), materialName: '钢材', warehouseName: '物料库' }]), inboundType: 'purchase', ownerType: 'COMPANY', projectId: null, projectName: null, planApprovalId: '9007199254740995', planNo: 'CG-COMPANY-01' }
  const page = harness('index.vue', { warehouseId: W1, embedded: true }, ['query'])
  page.page.get = async () => ({ list: [value], total: 1 }); await page.state.getList()
  assert.match(await renderInbound(page), /公司采购/); assert.equal(page.state.canCreate.value, false); assert.equal(page.state.canUpdate.value, false)
  const detail = harness('PurchaseInboundDetail.vue', {}, ['query']); detail.purchase.get = async () => value
  await detail.state.open('90'); const html = await renderInbound(detail)
  assert.match(html, /公司采购/); assert.match(html, /CG-COMPANY-01/); assert.doesNotMatch(html, /9007199254740995|编辑草稿/)
})


test('PH2-029 D1 统一列表拒绝缺归属或公司伪项目，不把异常采购显示为项目采购', async () => {
  for (const fields of [{ ownerType: undefined, projectId: null }, { ownerType: 'COMPANY', projectId: '0' }, { ownerType: 'PROJECT', projectId: '9007199254740992x' }, { ownerType: 'PROJECT', projectId: Number(W1) }]) {
    const h = harness('index.vue'); h.page.get = async () => ({ list: [{ ...draft([]), inboundType: 'purchase', ...fields }], total: 1 })
    await h.state.getList(); assert.match(h.state.errorMessage.value, /入库列表.*重新加载/); assert.deepEqual(h.state.list.value, [])
  }
})

const purchaseBatchDetail = (overrides = {}) => ({
  ...draft([{ id: '9223372036854775804', planItemId: '9223372036854775803', materialId: '31', materialName: '轴承', warehouseId: W1, warehouseName: '物料库', unit: '件', qty: '2', unitPrice: '17.25', specModel: '当前规格-C', batchSpecModel: '确认规格-B', batchId: '9223372036854775802', originalUnitPrice: '9999999999999999.12345678', effectiveUnitPrice: '1.23456789', priceVersion: 2 }]),
  status: 'confirmed', batchStatus: 'RECORDED', planApprovalId: '9223372036854775801', planNo: 'CG-D2-001', ...overrides
})
const columnText = (html, label) => {
  const match = new RegExp(String.raw`data-column="${label}"[^>]*>([\s\S]*?)</div>`).exec(html)
  assert.ok(match, `Missing rendered column: ${label}`)
  return match[1].replace(/<[^>]+>/g, '')
}

test('PH2-029 D2 详情真实模板区分当前与确认规格及原行和批次价格，来源只显示单号', async () => {
  const h = harness('PurchaseInboundDetail.vue', {}, ['query']), reads = []
  h.purchase.get = async id => { reads.push(id); return purchaseBatchDetail() }
  h.warehouse.getWarehouseSimpleList = async () => { throw new Error('详情不得请求仓库') }
  h.purchase.planItems = h.purchase.planProjects = async () => { throw new Error('详情不得重新查询采购来源') }
  await h.state.open('90'); const html = await renderInbound(h)
  assert.match(html, /已记录批次/); assert.match(html, /CG-D2-001/)
  assert.equal(columnText(html, '当前物料规格'), '当前物料规格当前规格-C')
  assert.equal(columnText(html, '批次确认规格'), '批次确认规格确认规格-B')
  assert.equal(columnText(html, '原入库单价（元）'), '原入库单价（元）17.25')
  assert.equal(columnText(html, '批次原价（元）'), '批次原价（元）9999999999999999.12345678')
  assert.equal(columnText(html, '批次有效价（元）'), '批次有效价（元）1.23456789')
  assert.equal(columnText(html, '价格版本'), '价格版本2')
  assert.doesNotMatch(html, /922337203685477580[1-4]|9007199254740993|编辑草稿/)
  assert.deepEqual(reads, ['90']); assert.deepEqual(h.pageCalls, []); assert.deepEqual(h.calls, [])
})

for (const [status, batchStatus, text] of [['draft', 'NOT_CONFIRMED', '尚未确认入库'], ['confirmed', 'NO_BATCH_RECORD', '原单无批次记录'], ['reversed', 'NO_BATCH_RECORD', '原单无批次记录']]) {
  test(`PH2-029 D2 ${status}/${batchStatus} 保留原行，不虚构批次价格`, async () => {
    const h = harness('PurchaseInboundDetail.vue', {}, ['query'])
    h.purchase.get = async () => purchaseBatchDetail({ status, batchStatus, items: [{ ...acceptanceRow(), materialName: '轴承', warehouseName: '物料库', specModel: '当前规格-C' }] })
    await h.state.open('90'); const html = await renderInbound(h)
    assert.match(html, new RegExp(text)); assert.match(html, /当前规格-C/)
    assert.equal(columnText(html, '原入库单价（元）'), '原入库单价（元）1.25')
    assert.doesNotMatch(html, /data-column="批次原价（元）"|data-column="批次有效价（元）"|确认规格-B/)
  })
}

test('PH2-029 D2 有效零价及版本零保留，空确认规格不回填当前规格', async () => {
  for (const absent of [null, undefined]) {
    const h = harness('PurchaseInboundDetail.vue', {}, ['query']), value = purchaseBatchDetail()
    Object.assign(value.items[0], { batchSpecModel: absent, effectiveUnitPrice: '0', priceVersion: 0 })
    h.purchase.get = async () => value
    await h.state.open('90'); const html = await renderInbound(h)
    assert.equal(columnText(html, '批次有效价（元）'), '批次有效价（元）0.00000000')
    assert.equal(columnText(html, '价格版本'), '价格版本0')
    assert.equal(columnText(html, '批次确认规格'), '批次确认规格—')
    assert.equal(columnText(html, '当前物料规格'), '当前物料规格当前规格-C')
  }
})

test('PH2-029 D2 切单和关闭立即隔离迟到详情，真实drawer事件接线', async () => {
  const h = harness('PurchaseInboundDetail.vue', {}, ['query']), old = deferred(), closing = deferred()
  h.purchase.get = id => id === '90' ? old.promise : Promise.resolve(purchaseBatchDetail({ id, inboundNo: '新单-91' }))
  const first = h.state.open('90'); await h.state.open('91')
  old.resolve(purchaseBatchDetail()); await first
  assert.equal(h.state.detail.value.inboundNo, '新单-91')
  h.purchase.get = () => closing.promise
  const pending = h.state.refreshIfOpen('91'); await renderInbound(h)
  h.drawerEvents['onUpdate:modelValue'](false)
  assert.equal(typeof h.drawerEvents.onClose, 'function', '关闭开始时须失效请求，不等过渡结束')
  h.drawerEvents.onClose()
  closing.resolve(purchaseBatchDetail()); await pending
  assert.equal(h.state.detail.value, undefined); assert.equal(h.state.loading.value, false)
})

test('PH2-029 D2 当前详情刷新失败清旧价格并中文重试，技术错误不直出', async () => {
  const h = harness('PurchaseInboundDetail.vue', {}, ['query'])
  h.purchase.get = async () => purchaseBatchDetail(); await h.state.open('90')
  const pending = deferred(); h.purchase.get = () => pending.promise
  const refreshing = h.state.refreshIfOpen('90')
  assert.equal(h.state.detail.value, undefined, '刷新时不能把旧有效价继续呈现为当前值')
  pending.reject(new Error('java.sql.SQLException internal stack')); await refreshing
  assert.match(h.state.error.value, /采购入库详情加载失败.*重试/)
  const html = await renderInbound(h)
  assert.doesNotMatch(html, /1\.23456789|java.sql|internal stack/); assert.match(html, /重新加载/)
  h.purchase.get = async () => purchaseBatchDetail(); await h.state.load()
  assert.equal(h.state.error.value, ''); assert.equal(h.state.detail.value.items[0].effectiveUnitPrice, '1.23456789')
})

const acceptanceBatchDetail = (overrides = {}) => ({
  ...draft([{ ...acceptanceRow(W1, '2.5000'), id: '9223372036854775804', acceptanceRecordId: '9223372036854775803', acceptanceNo: 'YS-C-001', materialName: '轴承', warehouseName: '物料库', specModel: '原单规格-A', unitPrice: '17.25', amount: '9007199254740993.12', batchId: '9223372036854775802', batchSpecModel: '确认规格-B', originalUnitPrice: '9999999999999999.12345678', effectiveUnitPrice: '1.23456789', priceVersion: 2 }]),
  status: 'confirmed', batchStatus: 'RECORDED', ...overrides
})
const productDetailApi = request => loadTs('api/project/material/inbound.ts', {
  '@/config/axios': request,
  '@/api/project/warehouse': loadTs('api/project/warehouse/index.ts', { '@/config/axios': {} })
})
const connectAcceptanceDetail = (h, response) => {
  const requests = []
  const api = productDetailApi({ get: async params => { requests.push(params); return response() } })
  h.product.getInbound = api.ProjectProductInboundApi.getInbound
  return requests
}

test('PH2-033 C 验收真实get保持原行与长批次ID，零价和版本零有效，不增加请求', async () => {
  const data = acceptanceBatchDetail(), requests = []
  Object.assign(data.items[0], { batchSpecModel: null, originalUnitPrice: '0', effectiveUnitPrice: '0.00000000', priceVersion: 0 })
  const api = productDetailApi({ get: async request => { requests.push(request); return data } })
  assert.deepEqual(await api.ProjectProductInboundApi.getInbound('90'), data)
  assert.deepEqual(requests, [{ url: '/project/product-inbound/get', params: { id: '90' } }])
})

for (const [name, change] of [
  ['缺批次状态', value => { delete value.batchStatus }],
  ['未知批次状态', value => { value.batchStatus = 'UNKNOWN' }],
  ['原单状态异常', value => { value.status = 'UNKNOWN' }],
  ['草稿已有批次', value => { value.status = 'draft' }],
  ['确认却未确认批次', value => { value.batchStatus = 'NOT_CONFIRMED' }],
  ['有记录缺明细', value => { value.items = [] }],
  ['明细不为数组', value => { value.items = null }],
  ['明细为空项', value => { value.items = [null] }],
  ['一行缺批次', value => { value.items.push(acceptanceRow()) }],
  ['缺原价', value => { delete value.items[0].originalUnitPrice }],
  ['缺有效价', value => { value.items[0].effectiveUnitPrice = null }],
  ['有效价为数字', value => { value.items[0].effectiveUnitPrice = 1.25 }],
  ['原价为负', value => { value.items[0].originalUnitPrice = '-1' }],
  ['价格超八位', value => { value.items[0].effectiveUnitPrice = '1.123456789' }],
  ['价格超十六整数位', value => { value.items[0].originalUnitPrice = '10000000000000000' }],
  ['批次ID为不安全数字', value => { value.items[0].batchId = Number(W1) }],
  ['批次ID超Long', value => { value.items[0].batchId = '9223372036854775808' }],
  ['版本为负', value => { value.items[0].priceVersion = -1 }],
  ['版本为小数', value => { value.items[0].priceVersion = 1.5 }],
  ['版本为字符串', value => { value.items[0].priceVersion = '1' }],
  ['版本超Integer', value => { value.items[0].priceVersion = 2147483648 }],
  ['规格类型异常', value => { value.items[0].batchSpecModel = 10 }],
  ['无批次状态夹带事实', value => { value.batchStatus = 'NO_BATCH_RECORD' }]
]) {
  test(`PH2-033 C 验收真实get拒绝${name}，不伪装无批次`, async () => {
    const value = acceptanceBatchDetail(); change(value)
    const api = productDetailApi({ get: async () => value })
    await assert.rejects(api.ProjectProductInboundApi.getInbound('90'), /验收入库详情.*失败/)
  })
}

test('PH2-033 C 验收详情真实模板补单位，原行和批次价分别精确展示且只读', async () => {
  const h = harness('index.vue', { warehouseId: W1, embedded: true }, ['query'])
  const requests = connectAcceptanceDetail(h, () => acceptanceBatchDetail())
  h.warehouse.getWarehouseSimpleList = async () => { throw new Error('详情不得请求仓库') }
  await h.state.openDetail('90'); const html = await renderInbound(h)
  assert.match(html, /已记录批次/); assert.match(html, /YS-C-001/)
  assert.equal(columnText(html, '单位'), '单位件')
  assert.equal(columnText(html, '原单规格'), '原单规格原单规格-A')
  assert.equal(columnText(html, '批次确认规格'), '批次确认规格确认规格-B')
  assert.equal(columnText(html, '数量'), '数量2.5')
  assert.equal(columnText(html, '原入库单价（元）'), '原入库单价（元）17.25000000')
  assert.equal(columnText(html, '原单金额（元）'), '原单金额（元）9007199254740993.12')
  assert.equal(columnText(html, '批次原价（元）'), '批次原价（元）9999999999999999.12345678')
  assert.equal(columnText(html, '批次有效价（元）'), '批次有效价（元）1.23456789')
  assert.equal(columnText(html, '价格版本'), '价格版本2')
  assert.doesNotMatch(html, /922337203685477580[234]|9007199254740993(?!\.12)|当前物料规格|编辑草稿/)
  assert.deepEqual(requests, [{ url: '/project/product-inbound/get', params: { id: '90' } }]); assert.deepEqual(h.calls, []); assert.deepEqual(h.pageCalls, [])
})

for (const [status, batchStatus, text] of [['draft', 'NOT_CONFIRMED', '尚未确认入库'], ['confirmed', 'NO_BATCH_RECORD', '暂无批次记录'], ['reversed', 'NO_BATCH_RECORD', '暂无批次记录']]) {
  test(`PH2-033 C 验收${status}/${batchStatus}中性展示并保留原行`, async () => {
    const h = harness('index.vue', { warehouseId: W1 }, ['query'])
    connectAcceptanceDetail(h, () => acceptanceBatchDetail({ status, batchStatus, items: [{ ...acceptanceRow(), amount: '1.25', batchId: null, batchSpecModel: null, originalUnitPrice: null, effectiveUnitPrice: null, priceVersion: null }] }))
    await h.state.openDetail('90'); const html = await renderInbound(h)
    assert.match(html, new RegExp(text)); assert.equal(columnText(html, '原单规格'), '原单规格M1')
    assert.equal(columnText(html, '原入库单价（元）'), '原入库单价（元）1.25000000')
    assert.doesNotMatch(html, /data-column="批次原价（元）"|data-column="批次有效价（元）"|历史旧单|待补批次/)
  })
}

test('PH2-033 C 验收零价版本零和空规格保留，不回填原单规格', async () => {
  const h = harness('index.vue', { warehouseId: W1 }, ['query']), value = acceptanceBatchDetail()
  Object.assign(value.items[0], { batchSpecModel: null, originalUnitPrice: '0', effectiveUnitPrice: '0', priceVersion: 0 })
  connectAcceptanceDetail(h, () => value)
  await h.state.openDetail('90'); const html = await renderInbound(h)
  assert.equal(columnText(html, '批次有效价（元）'), '批次有效价（元）0.00000000')
  assert.equal(columnText(html, '价格版本'), '价格版本0')
  assert.equal(columnText(html, '批次确认规格'), '批次确认规格—')
})

test('PH2-033 C 验收详情失败清旧有效价并中文重试，未知状态不显示无批次', async () => {
  const h = harness('index.vue', { warehouseId: W1 }, ['query']); let response = acceptanceBatchDetail()
  connectAcceptanceDetail(h, () => response); await h.state.openDetail('90')
  response = acceptanceBatchDetail({ batchStatus: 'UNKNOWN' }); await h.state.loadDetail('90')
  assert.equal(h.state.detail.value, undefined)
  assert.match(h.state.detailErrorMessage.value, /验收入库详情.*失败|验收入库详情未加载/)
  const html = await renderInbound(h)
  assert.match(html, /重试加载/); assert.doesNotMatch(html, /1\.23456789|暂无批次记录/)
  response = acceptanceBatchDetail(); await h.state.loadDetail('90')
  assert.equal(h.state.detailErrorMessage.value, ''); assert.equal(h.state.detail.value.items[0].effectiveUnitPrice, '1.23456789')
})

test('PH2-033 C 验收关闭和切单立即隔离晚响应，真实drawer关闭事件接线', async () => {
  const h = harness('index.vue', { warehouseId: W1 }, ['query']), old = deferred(), closing = deferred()
  h.product.getInbound = id => id === '90' ? old.promise : Promise.resolve(acceptanceBatchDetail({ id, inboundNo: '新单-91' }))
  const first = h.state.openDetail('90'); await h.state.openDetail('91')
  old.resolve(acceptanceBatchDetail()); await first
  assert.equal(h.state.detail.value.inboundNo, '新单-91')
  h.product.getInbound = () => closing.promise
  const pending = h.state.loadDetail('91'); await renderInbound(h)
  assert.equal(h.state.detail.value, undefined)
  h.drawerEvents['onUpdate:modelValue'](false)
  assert.equal(typeof h.drawerEvents.onClose, 'function', '关闭开始时清理在途详情')
  h.drawerEvents.onClose(); closing.resolve(acceptanceBatchDetail({ id: '91' })); await pending
  assert.equal(h.state.detail.value, undefined); assert.equal(h.state.detailLoading.value, false)
})

test('PH2-033 C 验收批次只读字段不进入既有草稿payload，表单仍校验两位价格', async () => {
  const h = harness('index.vue'); await prepareAcceptance(h)
  Object.assign(h.state.formData.items[0], acceptanceBatchDetail().items[0], { qty: '1', acceptanceRecordId: '51', amount: '17.25' })
  const payload = h.state.buildPayload()
  for (const field of ['batchId', 'batchSpecModel', 'originalUnitPrice', 'effectiveUnitPrice', 'priceVersion', 'amount']) assert.equal(Object.hasOwn(payload.items[0], field), false)
  assert.equal(h.state.isValidPrice('1.23456789'), false); assert.equal(h.state.isValidPrice('1.23'), true)
})
